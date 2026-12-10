package com.application.domain.magazine.service;

import com.application.domain.magazine.entity.MagazineArticle;
import com.application.domain.magazine.repository.MagazineArticleRepository;
import com.application.domain.news.dto.NewsCategory;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;

/**
 * 어드민 '뉴스' 메뉴의 저장소. 마크다운 입력을 받아 magazine_article(STORY) 에 쓴다.
 *
 * 예전엔 news 테이블에 썼다. 그런데 앱은 홈 피드의 글을 눌렀을 때 /api/v2/magazine/{id} 로 상세를 찾는다 —
 * news 에만 있는 글은 "글을 불러오지 못했습니다"가 됐다(#147). 앱이 읽는 곳은 magazine_article 하나로 통일한다.
 * 뉴스 카테고리(TREND 등)는 subcategory 에 한국어 라벨로 담는다 — 앱이 칩에 그대로 보여주는 값이다.
 */
@Service
@RequiredArgsConstructor
public class AdminStoryService {

    static final String STORY = "STORY";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** 어드민이 쓸 수 있는 글 종류 → 화면 라벨. 앱 매거진 탭의 분류와 같다. */
    public static final Map<String, String> KINDS = new java.util.LinkedHashMap<>();
    static {
        KINDS.put("STORY", "스토리");
        KINDS.put("GUIDE", "가이드");
        KINDS.put("BAR_PICK", "바 탐방기");
        KINDS.put("BAR_STORY", "바텐더 노트 (작가 연재)");
        KINDS.put("NEWS", "뉴스");
    }

    /**
     * 소분류를 비웠을 때 앱 칩에 나갈 라벨. 비워 두면 앱이 '뉴스'로 그려서,
     * 바 탐방기가 홈에 '뉴스'로 보였다(2026-11-15 운영 시뮬레이션에서 발견).
     */
    static final Map<String, String> DEFAULT_LABELS = Map.of(
            "STORY", "스토리",
            "GUIDE", "가이드",
            "BAR_PICK", "탐방기",
            "BAR_STORY", "바텐더 노트",
            "NEWS", "뉴스");

    private final MagazineArticleRepository repository;
    private final com.application.domain.bar.repository.BarRepository barRepository;

    @Transactional(readOnly = true)
    public List<Map<String, Object>> list() {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (MagazineArticle a : repository.findAll(Sort.by(Sort.Direction.DESC, "publishedAt", "id"))) {
            if (!KINDS.containsKey(a.getCategory())) continue;
            Map<String, Object> row = new HashMap<>();
            row.put("id", a.getId());
            row.put("title", a.getTitle());
            row.put("category", NewsCategory.codeOf(a.getSubcategory()));
            row.put("kind", a.getCategory());
            row.put("kind_label", KINDS.get(a.getCategory()));
            row.put("subcategory", a.getSubcategory());
            row.put("status", a.getStatus());
            row.put("author_name", a.getAuthorName());
            row.put("view_count", a.getViewCount());
            row.put("published_at", a.getPublishedAt());
            row.put("has_video", VideoLinks.fromRefs(a.getRefs()) != null);
            rows.add(row);
        }
        return rows;
    }

    /** 수정 화면용. 템플릿이 쓰던 news 컬럼 키를 그대로 맞춘다. */
    @Transactional(readOnly = true)
    public Map<String, Object> get(long id) {
        MagazineArticle a = find(id);
        Map<String, Object> m = new HashMap<>();
        m.put("id", a.getId());
        m.put("title", a.getTitle());
        m.put("summary", a.getDek());
        m.put("category", NewsCategory.codeOf(a.getSubcategory()));
        m.put("source", a.getAuthorName());
        // 대표 이미지가 영상 썸네일에서 온 것이면 본문에 되살리지 않는다 — 영상을 바꿔도 옛 썸네일이 남지 않게.
        String videoUrl = VideoLinks.fromRefs(a.getRefs());
        boolean heroFromVideo = a.getHeroImage() != null && a.getHeroImage().equals(videoThumbnail(videoUrl));
        m.put("content", MarkdownBlocks.toMarkdown(a.getContent(), heroFromVideo ? null : a.getHeroImage(),
                heroFromVideo ? null : a.getImageCaption()));
        m.put("video_url", videoUrl);
        m.put("published_at", a.getPublishedAt());
        m.put("kind", a.getCategory());
        m.put("subcategory", a.getSubcategory());
        m.put("author_bio", a.getAuthorBio());
        m.put("status", a.getStatus());
        return m;
    }

    @Transactional
    public long create(String title, String summary, String markdown, String category,
                       String source, LocalDateTime publishedAt) {
        MagazineArticle a = new MagazineArticle();
        a.setSlug("story-" + UUID.randomUUID().toString().substring(0, 12));
        a.setCategory(STORY);
        a.setStatus("PUBLISHED");
        a.setRefs("{}");
        a.setCreatedAt(LocalDateTime.now());
        apply(a, title, summary, markdown, category, source, publishedAt);
        return repository.save(a).getId();
    }

    @Transactional
    public void update(long id, String title, String summary, String markdown, String category,
                       String source, LocalDateTime publishedAt) {
        MagazineArticle a = find(id);
        String before = a.getContent();
        apply(a, title, summary, markdown, category, source, publishedAt);
        a.setContent(keepSpecLinks(before, a.getContent()));
    }

    /**
     * 모든 종류의 글 생성 (비개발자용 폼). subcategory 는 앱 칩에 보이는 한국어 라벨 그대로.
     * 본문 마크다운의 [[바:slug]] 줄은 바 카드가 되고, 그 바 페이지의 "관련 글"에 이 글이 뜬다.
     */
    @Transactional
    public long createArticle(String kind, String subcategory, String title, String summary, String markdown,
                              String videoUrl, String authorName, String authorBio, LocalDateTime publishedAt,
                              boolean publish) {
        requireKind(kind);
        MagazineArticle a = new MagazineArticle();
        a.setSlug(kind.toLowerCase().replace('_', '-') + "-" + UUID.randomUUID().toString().substring(0, 12));
        a.setCategory(kind);
        a.setRefs("{}");
        a.setCreatedAt(LocalDateTime.now());
        applyArticle(a, subcategory, title, summary, markdown, videoUrl, authorName, authorBio, publishedAt, publish);
        return repository.save(a).getId();
    }

    @Transactional
    public void updateArticle(long id, String kind, String subcategory, String title, String summary, String markdown,
                              String videoUrl, String authorName, String authorBio, LocalDateTime publishedAt,
                              boolean publish) {
        requireKind(kind);
        MagazineArticle a = find(id);
        String before = a.getContent();
        a.setCategory(kind);
        applyArticle(a, subcategory, title, summary, markdown, videoUrl, authorName, authorBio, publishedAt, publish);
        a.setContent(keepSpecLinks(before, a.getContent()));
    }

    /** 폼의 소분류 자동완성 재료: 종류별로 이미 쓰인 라벨. */
    @Transactional(readOnly = true)
    public Map<String, java.util.Set<String>> subcategorySuggestions() {
        Map<String, java.util.Set<String>> out = new java.util.LinkedHashMap<>();
        KINDS.keySet().forEach(k -> out.put(k, new java.util.TreeSet<>()));
        for (MagazineArticle a : repository.findAll()) {
            if (a.getSubcategory() != null && out.containsKey(a.getCategory())) {
                out.get(a.getCategory()).add(a.getSubcategory());
            }
        }
        return out;
    }

    private void applyArticle(MagazineArticle a, String subcategory, String title, String summary, String markdown,
                              String videoUrl, String authorName, String authorBio, LocalDateTime publishedAt,
                              boolean publish) {
        if (title == null || title.isBlank()) throw new IllegalArgumentException("제목을 입력해 주세요");
        VideoLinks.Video video = VideoLinks.normalize(videoUrl);
        MarkdownBlocks.Result r = MarkdownBlocks.toBlocks(markdown);
        // 본문에 사진이 없으면 유튜브 썸네일을 대표 사진으로 쓴다 — 목록 카드가 비지 않게.
        String hero = r.heroImage() != null ? r.heroImage() : (video != null ? video.thumbnail() : null);
        a.setTitle(title.strip());
        a.setDek(blankToNull(summary));
        String label = blankToNull(subcategory);
        a.setSubcategory(label != null ? label : DEFAULT_LABELS.get(a.getCategory()));
        a.setAuthorName(blankToNull(authorName));
        a.setAuthorBio(blankToNull(authorBio));
        a.setContent(fillBarCards(r.contentJson()));
        a.setRefs(VideoLinks.toRefs(a.getRefs(), video));
        a.setHeroImage(hero);
        a.setCoverImage(hero);
        a.setThumbnail(hero);
        a.setImageCaption(r.heroImage() != null ? r.heroCaption() : null);
        a.setWordCount(r.charCount());
        a.setReadingTimeMin(Math.max(1, Math.round(r.charCount() / 500f)));
        a.setPublishedAt(publishedAt);
        a.setStatus(publish ? "PUBLISHED" : "DRAFT");
        a.setUpdatedAt(LocalDateTime.now());
    }

    /** bar_card 블록에 바 이름·한 줄 소개·사진·동네를 채운다. 없는 slug 는 그대로 둔다(앱이 이름 없는 카드는 건너뛴다). */
    private String fillBarCards(String contentJson) {
        try {
            ArrayNode blocks = (ArrayNode) MAPPER.readTree(contentJson);
            for (JsonNode b : blocks) {
                if (!"bar_card".equals(b.path("type").asText())) continue;
                String slug = b.path("bar_slug").asText();
                barRepository.findBySlugAndStatus(slug, "ACTIVE").ifPresent(bar -> {
                    ObjectNode o = (ObjectNode) b;
                    o.put("name", bar.getNameKo());
                    o.put("tagline", bar.getTagline());
                    o.put("image", bar.getHeroImage());
                    o.put("area", bar.getArea());
                });
            }
            return blocks.toString();
        } catch (Exception e) {
            return contentJson;
        }
    }

    private static String videoThumbnail(String videoUrl) {
        try {
            VideoLinks.Video v = VideoLinks.normalize(videoUrl);
            return v != null ? v.thumbnail() : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static void requireKind(String kind) {
        if (kind == null || !KINDS.containsKey(kind)) throw new IllegalArgumentException("글 종류를 골라 주세요");
    }

    @Transactional
    public void delete(long id) {
        repository.delete(find(id));
    }

    private MagazineArticle find(long id) {
        return repository.findById(id)
                .filter(a -> KINDS.containsKey(a.getCategory()))
                .orElseThrow(() -> new NoSuchElementException("글이 없습니다: " + id));
    }

    private static void apply(MagazineArticle a, String title, String summary, String markdown, String category,
                              String source, LocalDateTime publishedAt) {
        MarkdownBlocks.Result r = MarkdownBlocks.toBlocks(markdown);
        a.setTitle(title);
        a.setDek(blankToNull(summary));
        a.setSubcategory(NewsCategory.labelOf(category));
        a.setAuthorName(blankToNull(source));
        a.setContent(r.contentJson());
        a.setHeroImage(r.heroImage());
        a.setCoverImage(r.heroImage());
        a.setThumbnail(r.heroImage());
        a.setImageCaption(r.heroCaption());
        a.setWordCount(r.charCount());
        a.setReadingTimeMin(Math.max(1, Math.round(r.charCount() / 500f)));
        a.setPublishedAt(publishedAt);
        a.setUpdatedAt(LocalDateTime.now());
    }

    /**
     * 스펙 카드의 칵테일 연결(cocktail_id·이름·사진)은 마크다운 표로 표현되지 않는다.
     * 수정 저장 때 이게 날아가지 않도록, 이전 본문의 스펙 카드에서 순서대로 옮겨 붙인다.
     */
    private static String keepSpecLinks(String beforeJson, String afterJson) {
        try {
            JsonNode before = MAPPER.readTree(beforeJson == null ? "[]" : beforeJson);
            ArrayNode after = (ArrayNode) MAPPER.readTree(afterJson);
            List<JsonNode> oldSpecs = new ArrayList<>();
            for (JsonNode b : before) {
                if ("cocktail_spec".equals(b.path("type").asText())) oldSpecs.add(b);
            }
            Iterator<JsonNode> old = oldSpecs.iterator();
            for (JsonNode b : after) {
                if (!"cocktail_spec".equals(b.path("type").asText()) || !old.hasNext()) continue;
                JsonNode prev = old.next();
                for (String key : List.of("name", "name_en", "image", "cocktail_id")) {
                    if (prev.has(key)) ((ObjectNode) b).set(key, prev.get(key));
                }
            }
            return after.toString();
        } catch (Exception e) {
            return afterJson;
        }
    }

    private static String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.strip();
    }
}
