package com.application.domain.drink.service;

import com.application.common.exception.custom.CustomApiException;
import com.application.common.upload.ImageStorage;
import com.application.domain.bar.entity.Bar;
import com.application.domain.bar.repository.BarRepository;
import com.application.domain.bar.repository.BarVisitSessionRepository;
import com.application.domain.cocktail.entity.Cocktail;
import com.application.domain.cocktail.repository.CocktailRepository;
import com.application.domain.drink.dto.DrinkLogCreateRequest;
import com.application.domain.drink.dto.DrinkLogDto;
import com.application.domain.drink.dto.DrinkLogPageDto;
import com.application.domain.drink.entity.DrinkLog;
import com.application.domain.drink.entity.DrinkLogBlock;
import com.application.domain.drink.entity.DrinkLogReport;
import com.application.domain.drink.repository.DrinkLogBlockRepository;
import com.application.domain.drink.repository.DrinkLogReportRepository;
import com.application.domain.drink.repository.DrinkLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 마신 잔 체크인 (설계서 2026-11-01 "기능 명세 2").
 *
 * <ul>
 *   <li>verified: 최근 {@value #VERIFY_WINDOW_HOURS}시간 안에 그 바의 QR 방문 세션을 받았으면 true. 바 통계는 이것만 센다.</li>
 *   <li>신고가 {@value #AUTO_HIDE_REPORTS}건 쌓이면 자동으로 숨긴다. 어드민이 다시 보이게 할 수 있다.</li>
 *   <li>작성자를 차단하면 그 사람의 기록이 차단한 회원에게 보이지 않고, 그 기록은 신고로도 접수된다.</li>
 *   <li>사진 URL 은 이 서버가 저장한 것만 받는다 — 앱이 임의 외부 주소를 실어 보내지 못하게.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DrinkLogService {

    static final int VERIFY_WINDOW_HOURS = 12;
    static final int AUTO_HIDE_REPORTS = 3;
    static final int DAILY_LIMIT = 30;
    private static final int MAX_PAGE = 50;
    private static final String ACTIVE = "ACTIVE";

    private final DrinkLogRepository drinkLogRepository;
    private final DrinkLogReportRepository reportRepository;
    private final BarRepository barRepository;
    private final BarVisitSessionRepository visitSessionRepository;
    private final CocktailRepository cocktailRepository;
    private final ImageStorage imageStorage;
    private final DrinkLogBlockRepository blockRepository;

    @Transactional
    public DrinkLogDto create(Long memberId, DrinkLogCreateRequest req) {
        if (req == null) throw new CustomApiException("기록할 내용이 없어요");

        String customName = trimToNull(req.customName());
        Long cocktailId = req.cocktailId();
        if (cocktailId == null && customName == null) {
            throw new CustomApiException("어떤 잔을 마셨는지 골라 주세요");
        }
        if (customName != null && customName.length() > 80) {
            throw new CustomApiException("잔 이름은 80자까지 쓸 수 있어요");
        }
        if (cocktailId != null && !cocktailRepository.existsById(cocktailId)) {
            throw new CustomApiException("존재하지 않는 칵테일입니다");
        }
        Integer rating = req.rating();
        if (rating != null && (rating < 1 || rating > 5)) {
            throw new CustomApiException("별점은 1~5 사이로 골라 주세요");
        }
        String memo = trimToNull(req.memo());
        if (memo != null && memo.length() > 200) {
            throw new CustomApiException("메모는 200자까지 쓸 수 있어요");
        }
        String photoUrl = trimToNull(req.photoUrl());
        if (photoUrl != null && !imageStorage.isOwnUrl(photoUrl)) {
            throw new CustomApiException("사진은 앱에서 올린 것만 쓸 수 있어요");
        }
        if (drinkLogRepository.countByMemberIdAndCreatedAtAfter(memberId, LocalDateTime.now().minusDays(1)) >= DAILY_LIMIT) {
            throw new CustomApiException("오늘은 더 기록할 수 없어요. 내일 다시 남겨 주세요");
        }

        Bar bar = null;
        String slug = trimToNull(req.barSlug());
        if (slug != null) {
            bar = barRepository.findBySlugAndStatus(slug, ACTIVE)
                    .orElseThrow(() -> new CustomApiException("존재하지 않는 바입니다"));
        }
        boolean verified = bar != null && isVerifiedVisit(memberId, bar.getId());

        DrinkLog saved = drinkLogRepository.save(DrinkLog.create(
                memberId, bar == null ? null : bar.getId(), cocktailId, customName, rating, photoUrl, memo, verified));
        return toDtos(List.of(saved), memberId).get(0);
    }

    public DrinkLogPageDto mine(Long memberId, Long cursor, Integer limit) {
        int size = clamp(limit, 20);
        List<DrinkLog> rows = drinkLogRepository.findMine(memberId, cursor, PageRequest.of(0, size + 1));
        boolean more = rows.size() > size;
        List<DrinkLog> page = more ? rows.subList(0, size) : rows;
        Long next = more ? page.get(page.size() - 1).getId() : null;
        return new DrinkLogPageDto(toDtos(page, memberId), next, drinkLogRepository.countByMemberId(memberId));
    }

    /** 바 페이지 "여기서 마신 잔". 공개(VISIBLE)만. memberId 는 mine 판정용(비로그인 null). */
    public List<DrinkLogDto> forBar(String slug, Integer limit, Long memberId) {
        Bar bar = barRepository.findBySlugAndStatus(slug, ACTIVE)
                .orElseThrow(() -> new CustomApiException("존재하지 않는 바입니다"));
        PageRequest page = PageRequest.of(0, clamp(limit, 20));
        List<Long> blocked = memberId == null ? List.of() : blockRepository.findBlockedIds(memberId);
        List<DrinkLog> rows = blocked.isEmpty()
                ? drinkLogRepository.findByBarIdAndStatusOrderByCreatedAtDesc(bar.getId(), DrinkLog.VISIBLE, page)
                : drinkLogRepository.findByBarIdAndStatusAndMemberIdNotInOrderByCreatedAtDesc(
                        bar.getId(), DrinkLog.VISIBLE, blocked, page);
        return toDtos(rows, memberId);
    }

    public long countForBar(Long barId) {
        return drinkLogRepository.countByBarIdAndStatus(barId, DrinkLog.VISIBLE);
    }

    @Transactional
    public void delete(Long memberId, Long id) {
        DrinkLog d = drinkLogRepository.findById(id)
                .orElseThrow(() -> new CustomApiException("존재하지 않는 기록입니다"));
        if (!d.getMemberId().equals(memberId)) {
            throw new CustomApiException("내 기록만 지울 수 있어요");
        }
        drinkLogRepository.delete(d);
    }

    @Transactional
    public void report(Long memberId, Long id, String reason) {
        DrinkLog d = drinkLogRepository.findById(id)
                .orElseThrow(() -> new CustomApiException("존재하지 않는 기록입니다"));
        if (d.getMemberId().equals(memberId)) {
            throw new CustomApiException("내 기록은 신고할 수 없어요");
        }
        if (reportRepository.existsByDrinkLogIdAndReporterMemberId(id, memberId)) {
            return; // 멱등: 이미 신고했다
        }
        String r = trimToNull(reason);
        reportRepository.save(DrinkLogReport.of(id, memberId, r == null ? null : truncate(r, 200)));
        d.addReport();
        if (d.getReportCount() >= AUTO_HIDE_REPORTS) {
            d.hide();
        }
    }

    /**
     * 기록 작성자를 차단한다. 앱은 작성자 id 를 모르므로 기록 id 로 받는다.
     * 차단은 운영자가 알아야 하는 신호라 그 기록을 신고로도 접수한다(멱등).
     */
    @Transactional
    public void blockAuthor(Long memberId, Long drinkLogId) {
        DrinkLog d = drinkLogRepository.findById(drinkLogId)
                .orElseThrow(() -> new CustomApiException("존재하지 않는 기록입니다"));
        Long author = d.getMemberId();
        if (author.equals(memberId)) {
            throw new CustomApiException("나는 차단할 수 없어요");
        }
        if (!blockRepository.existsByBlockerMemberIdAndBlockedMemberId(memberId, author)) {
            blockRepository.save(DrinkLogBlock.of(memberId, author));
        }
        report(memberId, drinkLogId, "BLOCK");
    }

    boolean isVerifiedVisit(Long memberId, Long barId) {
        LocalDateTime since = LocalDateTime.now().minusHours(VERIFY_WINDOW_HOURS);
        return visitSessionRepository.findByBarIdAndMemberIdAndRevokedFalse(barId, memberId)
                .map(s -> s.getIssuedAt() != null && s.getIssuedAt().isAfter(since))
                .orElse(false);
    }

    /** 바·칵테일 이름을 한 번에 모아 붙인다 (N+1 회피). */
    List<DrinkLogDto> toDtos(List<DrinkLog> logs, Long viewerId) {
        Set<Long> barIds = logs.stream().map(DrinkLog::getBarId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> cocktailIds = logs.stream().map(DrinkLog::getCocktailId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, Bar> bars = barIds.isEmpty() ? Map.of()
                : barRepository.findAllById(barIds).stream().collect(Collectors.toMap(Bar::getId, Function.identity()));
        Map<Long, Cocktail> cocktails = cocktailIds.isEmpty() ? Map.of()
                : cocktailRepository.findAllById(cocktailIds).stream().collect(Collectors.toMap(Cocktail::getId, Function.identity()));

        List<DrinkLogDto> out = new ArrayList<>(logs.size());
        for (DrinkLog d : logs) {
            Bar b = d.getBarId() == null ? null : bars.get(d.getBarId());
            Cocktail c = d.getCocktailId() == null ? null : cocktails.get(d.getCocktailId());
            String name = d.getCustomName() != null ? d.getCustomName() : (c != null ? c.getKorName() : "이름 없는 잔");
            out.add(new DrinkLogDto(
                    d.getId(),
                    b == null ? null : b.getSlug(),
                    b == null ? null : b.getNameKo(),
                    d.getCocktailId(),
                    name,
                    c == null ? null : c.getImageUrl(),
                    d.getRating() == null ? null : d.getRating().intValue(),
                    d.getPhotoUrl(),
                    d.getMemo(),
                    d.isVerified(),
                    viewerId != null && viewerId.equals(d.getMemberId()),
                    d.getCreatedAt().atZone(java.time.ZoneId.systemDefault()).toOffsetDateTime()));
        }
        return out;
    }

    private static int clamp(Integer limit, int dflt) {
        if (limit == null || limit <= 0) return dflt;
        return Math.min(limit, MAX_PAGE);
    }

    private static String trimToNull(String s) {
        if (s == null) return null;
        String t = s.strip();
        return t.isEmpty() ? null : t;
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }
}
