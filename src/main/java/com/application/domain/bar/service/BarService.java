package com.application.domain.bar.service;

import com.application.domain.bar.dto.response.BarTagsDto;
import com.application.domain.magazine.repository.MagazineArticleRepository;
import com.application.common.exception.custom.CustomApiException;
import com.application.common.util.DistanceCalculator;
import com.application.common.util.DistanceCalculator.BoundingBox;
import com.application.domain.bar.dto.response.BarDetailDto;
import com.application.domain.bar.dto.response.BarListItemDto;
import com.application.domain.bar.entity.Bar;
import com.application.domain.bar.repository.BarRepository;
import com.application.domain.bar.repository.BarVisitRepository;
import com.application.domain.bar.repository.SignatureCocktailQuery;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class BarService {

    private static final String ACTIVE = "ACTIVE";
    private static final int MAX_LIMIT = 50;
    private static final double MAX_RADIUS_M = 50_000.0;

    private final BarRepository barRepository;
    private final BarVisitRepository barVisitRepository;
    private final SignatureCocktailQuery signatureCocktailQuery;
    private final DistanceCalculator distanceCalculator;
    private final MagazineArticleRepository magazineArticleRepository;
    private final com.application.domain.drink.repository.DrinkLogRepository drinkLogRepository;
    private final com.application.domain.bar.support.BarShareLinks shareLinks;

    /**
     * 목록. sort=curated(featuredWeight desc) | recent(updatedAt desc) | distance(lat/lng 필수).
     * 프론트(BarListScreen)는 data 를 **배열 그대로** 받는다.
     */
    public List<BarListItemDto> getBars(String sort, Integer limit, Double lat, Double lng) {
        return getBars(sort, limit, lat, lng, null, null);
    }

    /**
     * mood/style 을 주면 그 태그를 가진 바만(#149). 바 탭 정체성 "주변에서 무드에 맞는 바 추천"의 필터.
     * 바 수가 수십 단위라 DB 에서 넉넉히(MAX) 읽고 메모리에서 거른다 — jsonb 연산자를 쓰지 않아 H2 테스트와도 호환.
     */
    public List<BarListItemDto> getBars(String sort, Integer limit, Double lat, Double lng, String mood, String style) {
        return getBars(sort, limit, lat, lng, mood, style, null);
    }

    /** area: 동네(bar.area) 하나로 거른다. 밀집 전략(논현·신사, 성수)의 첫 화면. */
    public List<BarListItemDto> getBars(String sort, Integer limit, Double lat, Double lng, String mood, String style, String area) {
        int size = clampLimit(limit);
        boolean filtered = !isBlank(mood) || !isBlank(style) || !isBlank(area);
        int fetch = filtered ? MAX_LIMIT : size;
        String s = (sort == null || sort.isBlank()) ? "curated" : sort.toLowerCase();

        return switch (s) {
            case "distance" -> {
                if (lat == null || lng == null) {
                    throw new CustomApiException("거리순 정렬에는 lat, lng 이 필요합니다");
                }
                yield nearby(lat, lng, 3_000.0, size, mood, style, area);
            }
            case "recent" -> barRepository
                    .findByStatusOrderByUpdatedAtDesc(ACTIVE, PageRequest.of(0, fetch))
                    .stream().filter(b -> matches(b, mood, style, area)).limit(size)
                    .map(b -> BarListItemDto.of(b, null)).toList();
            case "curated" -> barRepository
                    .findByStatusOrderByFeaturedWeightDesc(ACTIVE, PageRequest.of(0, fetch))
                    .stream().filter(b -> matches(b, mood, style, area)).limit(size)
                    .map(b -> BarListItemDto.of(b, null)).toList();
            default -> throw new CustomApiException("지원하지 않는 정렬입니다: " + sort);
        };
    }

    /**
     * 주변 검색. bounding-box 로 DB 선필터(인덱스 사용) → 하버사인으로 정밀 필터 + 정렬.
     * PostGIS 미사용.
     */
    public List<BarListItemDto> nearby(double lat, double lng, Double radiusM, Integer limit) {
        return nearby(lat, lng, radiusM, limit, null, null);
    }

    public List<BarListItemDto> nearby(double lat, double lng, Double radiusM, Integer limit, String mood, String style) {
        return nearby(lat, lng, radiusM, limit, mood, style, null);
    }

    public List<BarListItemDto> nearby(double lat, double lng, Double radiusM, Integer limit, String mood, String style, String area) {
        int size = clampLimit(limit);
        double radius = (radiusM == null || radiusM <= 0) ? 3_000.0 : Math.min(radiusM, MAX_RADIUS_M);

        record Scored(Bar bar, double meters) {}

        BoundingBox box = distanceCalculator.boundingBox(lat, lng, radius);
        List<Bar> candidates = barRepository.findWithinBoundingBox(
                ACTIVE,
                BigDecimal.valueOf(box.minLat()), BigDecimal.valueOf(box.maxLat()),
                BigDecimal.valueOf(box.minLng()), BigDecimal.valueOf(box.maxLng()));

        return candidates.stream()
                .map(b -> new Scored(b, distanceCalculator.distanceMeters(
                        lat, lng, b.getLat().doubleValue(), b.getLng().doubleValue())))
                .filter(x -> x.meters() <= radius)                     // 박스 모서리 위양성 제거
                .filter(x -> matches(x.bar(), mood, style, area))
                .sorted(Comparator.comparingDouble(Scored::meters))
                .limit(size)
                .map(x -> BarListItemDto.of(x.bar(), round1(x.meters() / 1000.0)))  // FE 는 km 를 기대한다
                .toList();
    }

    /** 상세. memberId 가 null 이면 isVisited=false. */
    public BarDetailDto getBySlug(String slug, Long memberId) {
        Bar bar = barRepository.findBySlugAndStatus(slug, ACTIVE)
                .orElseThrow(() -> new CustomApiException("존재하지 않는 바입니다"));

        boolean visited = memberId != null
                && barVisitRepository.existsByMemberIdAndBarId(memberId, bar.getId());

        List<BarDetailDto.RelatedArticleDto> related = magazineArticleRepository
                .findPublishedMentioningBar("%\"" + bar.getSlug() + "\"%").stream()
                .map(a -> new BarDetailDto.RelatedArticleDto(a.getId(), a.getTitle(), a.getThumbnail(), a.getSubcategory()))
                .toList();

        long drinkCount = drinkLogRepository.countByBarIdAndStatus(
                bar.getId(), com.application.domain.drink.entity.DrinkLog.VISIBLE);
        return BarDetailDto.of(bar, signatureCocktailQuery.findByBarId(bar.getId()), visited, related,
                drinkCount, shareLinks.forSlug(bar.getSlug()));
    }

    /** 무드·스타일 칩 재료. 영업 중인 바에 실제로 붙은 태그만, 많이 쓰인 순. */
    public BarTagsDto tags() {
        Map<String, Long> moods = new LinkedHashMap<>();
        Map<String, Long> styles = new LinkedHashMap<>();
        Map<String, Long> areas = new LinkedHashMap<>();
        for (Bar b : barRepository.findByStatusOrderByFeaturedWeightDesc(ACTIVE, PageRequest.of(0, 500))) {
            b.getMoods().forEach(m -> moods.merge(m, 1L, Long::sum));
            b.getStyles().forEach(st -> styles.merge(st, 1L, Long::sum));
            if (!isBlank(b.getArea())) areas.merge(b.getArea().strip(), 1L, Long::sum);
        }
        return new BarTagsDto(ranked(moods), ranked(styles), ranked(areas));
    }

    private static List<BarTagsDto.TagCount> ranked(Map<String, Long> counts) {
        return counts.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .map(e -> new BarTagsDto.TagCount(e.getKey(), e.getValue()))
                .toList();
    }

    private static boolean matches(Bar b, String mood, String style, String area) {
        return (isBlank(mood) || b.getMoods().contains(mood.strip()))
                && (isBlank(style) || b.getStyles().contains(style.strip()))
                && (isBlank(area) || area.strip().equals(b.getArea() == null ? null : b.getArea().strip()));
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    public Bar getActiveBarOrThrow(String slug) {
        return barRepository.findBySlugAndStatus(slug, ACTIVE)
                .orElseThrow(() -> new CustomApiException("존재하지 않는 바입니다"));
    }

    private int clampLimit(Integer limit) {
        if (limit == null || limit <= 0) return 30;
        return Math.min(limit, MAX_LIMIT);
    }

    private double round1(double km) {
        return Math.round(km * 10.0) / 10.0;
    }
}
