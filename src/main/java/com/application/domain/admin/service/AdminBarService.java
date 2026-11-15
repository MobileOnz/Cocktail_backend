package com.application.domain.admin.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/**
 * 관리자 바/메뉴/QR/신고 데이터 접근 (T-19).
 *
 * <p>s4 소유의 bar 도메인 엔티티/리포지토리를 <b>수정하지 않기</b> 위해, 그리고 s4가 그 코드를
 * 동시 편집 중이라 컴파일 결합을 피하기 위해, 이미 검증된(ddl-auto:validate 통과) V5/V6 테이블에
 * 네이티브 SQL(JdbcTemplate)로만 접근한다. (T-18의 AdminContentService 와 동일 전략)</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AdminBarService {

    private final JdbcTemplate jdbc;
    private static final SecureRandom RANDOM = new SecureRandom();

    // ─────────────────────────── 바 CRUD ───────────────────────────

    public List<Map<String, Object>> listBars() {
        return jdbc.queryForList(
                "SELECT b.id, b.slug, b.name_ko, b.name_en, b.address, b.status, b.area, b.is_partner, b.hero_image, " +
                "  (SELECT COUNT(*) FROM drink_log d WHERE d.bar_id = b.id AND d.status = 'VISIBLE') AS drink_count, " +
                "  (SELECT COUNT(*) FROM bar_menu_item i WHERE i.bar_id = b.id) AS menu_count, " +
                "  (SELECT COUNT(*) FROM bar_visit v WHERE v.bar_id = b.id) AS visit_count " +
                "FROM bar b ORDER BY b.name_ko");
    }

    public Map<String, Object> getBar(long id) {
        return jdbc.queryForMap("SELECT * FROM bar WHERE id = ?", id);
    }

    /** 무드·스타일 기본 어휘. 폼은 이것 + 이미 쓰인 태그를 칩으로 보여준다 — 같은 뜻 다른 표기를 줄이려고. */
    public static final List<String> MOOD_VOCAB = List.of(
            "조용한 대화", "혼술", "데이트", "활기찬", "입문 환영", "음악", "단체", "늦은 밤", "특별한 날", "루프탑");
    public static final List<String> STYLE_VOCAB = List.of(
            "클래식", "시그니처", "하이볼", "위스키", "논알콜", "한식 재료", "트로피컬");

    /** 바 프로필(#149 V26 + V28). 어드민 폼 한 장에서 받는다. */
    public record BarForm(
            String slug, String nameKo, String nameEn, String area, String address, Double lat, Double lng,
            String phone, String tagline, String description, String heroImage, String status,
            List<String> moods, List<String> styles, String priceBand, Boolean partner, Integer openedYear,
            String heritage, String signature, Boolean soloFriendly, String seating, String bartender,
            String notice, Double featuredWeight,
            String hoursMon, String hoursTue, String hoursWed, String hoursThu, String hoursFri, String hoursSat,
            String hoursSun) {}

    /** 요일 키 순서. 앱(lib/barHours.ts)과 같다. */
    public static final List<String> DAYS = List.of("mon", "tue", "wed", "thu", "fri", "sat", "sun");

    /**
     * 요일별 입력을 hours jsonb 로. 칸마다 "19:00-02:00" 이나 "휴무"(쉼·closed 도 받음).
     * 비운 요일은 넣지 않는다(앱은 '영업시간 정보 없음'으로 본다). 모두 비우면 null.
     * 새벽 영업은 끝 시각이 시작보다 작게 적는다(19:00-02:00). 앱이 다음 날로 넘겨 계산한다.
     */
    static String hoursJson(BarForm f) {
        String[] in = {f.hoursMon(), f.hoursTue(), f.hoursWed(), f.hoursThu(), f.hoursFri(), f.hoursSat(), f.hoursSun()};
        java.util.LinkedHashMap<String, String> m = new java.util.LinkedHashMap<>();
        for (int i = 0; i < 7; i++) {
            String v = in[i] == null ? "" : in[i].strip().replace('~', '-').replace(" ", "");
            if (v.isEmpty()) continue;
            if (v.equals("휴무") || v.equals("쉼") || v.equalsIgnoreCase("closed")) {
                m.put(DAYS.get(i), "closed");
                continue;
            }
            // "19:00-02:00", "1900-0200", "19시-2시", "19시30분-2시" 를 모두 받는다
            java.util.regex.Matcher mt = java.util.regex.Pattern.compile(
                    "^(\\d{1,2})(?:[:시]?(\\d{2})분?|시)?-(\\d{1,2})(?:[:시]?(\\d{2})분?|시)?$").matcher(v);
            if (!mt.matches()) {
                throw new IllegalArgumentException("영업시간은 19:00-02:00 처럼 적거나 '휴무'라고 적어 주세요: " + in[i]);
            }
            int sh = Integer.parseInt(mt.group(1)), eh = Integer.parseInt(mt.group(3));
            if (sh > 24 || eh > 24) {
                throw new IllegalArgumentException("시각은 24시까지만 적을 수 있어요: " + in[i]);
            }
            String sm = mt.group(2) == null ? "00" : mt.group(2), em = mt.group(4) == null ? "00" : mt.group(4);
            m.put(DAYS.get(i), String.format("%02d:%s-%02d:%s", sh, sm, eh, em));
        }
        return m.isEmpty() ? null : toJsonMap(m);
    }

    private static String toJsonMap(java.util.Map<String, String> m) {
        StringBuilder sb = new StringBuilder("{");
        m.forEach((k, v) -> sb.append(sb.length() > 1 ? "," : "").append('"').append(k).append("\":\"").append(v).append('"'));
        return sb.append('}').toString();
    }

    public List<String> moodChoices() {
        return merge(MOOD_VOCAB, jdbc.queryForList(
                "SELECT DISTINCT jsonb_array_elements_text(moods) FROM bar", String.class));
    }

    public List<String> styleChoices() {
        return merge(STYLE_VOCAB, jdbc.queryForList(
                "SELECT DISTINCT jsonb_array_elements_text(styles) FROM bar", String.class));
    }

    private static List<String> merge(List<String> base, List<String> used) {
        java.util.LinkedHashSet<String> all = new java.util.LinkedHashSet<>(base);
        used.stream().filter(t -> t != null && !t.isBlank()).sorted().forEach(all::add);
        return List.copyOf(all);
    }

    /** slug 를 비우면 영문 이름에서 만든다. 영문 이름도 없으면 bar-xxxxxx. */
    public String resolveSlug(String slug, String nameEn) {
        String s = blankToNull(slug);
        if (s == null && nameEn != null) {
            s = nameEn.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("(^-+|-+$)", "");
        }
        if (s == null || s.isEmpty()) {
            s = "bar-" + Long.toString(Math.abs(RANDOM.nextLong()), 36).substring(0, 6);
        }
        if (!s.matches("[a-z0-9-]{2,50}")) {
            throw new IllegalArgumentException("주소용 이름(slug)은 영문 소문자·숫자·하이픈만 쓸 수 있어요: " + s);
        }
        Integer dup = jdbc.queryForObject("SELECT COUNT(*) FROM bar WHERE slug = ?", Integer.class, s);
        if (dup != null && dup > 0) {
            throw new IllegalArgumentException("이미 있는 주소용 이름이에요: " + s + " — 다른 이름을 적어 주세요");
        }
        return s;
    }

    @Transactional
    public long createBar(BarForm f) {
        validate(f);
        String slug = resolveSlug(f.slug(), f.nameEn());
        Long id = jdbc.queryForObject(
                "INSERT INTO bar (slug, name_ko, name_en, address, lat, lng, phone, description, hero_image, status) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id",
                Long.class, slug, f.nameKo().strip(), blankToNull(f.nameEn()), f.address().strip(), f.lat(), f.lng(),
                blankToNull(f.phone()), blankToNull(f.description()), blankToNull(f.heroImage()),
                f.status() == null || f.status().isBlank() ? "ACTIVE" : f.status());
        updateBar(id, f);
        return id;
    }

    @Transactional
    public void updateBar(long id, BarForm f) {
        validate(f);
        jdbc.update(
                "UPDATE bar SET name_ko=?, name_en=?, address=?, lat=?, lng=?, phone=?, description=?, hero_image=?, " +
                "status=?, area=?, tagline=?, moods=?::jsonb, styles=?::jsonb, price_band=?, is_partner=?, opened_year=?, " +
                "heritage=?, signature=?, solo_friendly=?, seating=?, bartender=?, notice=?, featured_weight=?, " +
                "hours=?::jsonb, updated_at=now() WHERE id=?",
                f.nameKo().strip(), blankToNull(f.nameEn()), f.address().strip(), f.lat(), f.lng(), blankToNull(f.phone()),
                blankToNull(f.description()), blankToNull(f.heroImage()),
                f.status() == null || f.status().isBlank() ? "ACTIVE" : f.status(),
                blankToNull(f.area()), blankToNull(f.tagline()), toJson(f.moods()), toJson(f.styles()),
                blankToNull(f.priceBand()), Boolean.TRUE.equals(f.partner()), f.openedYear(),
                blankToNull(f.heritage()), blankToNull(f.signature()), f.soloFriendly(), blankToNull(f.seating()),
                blankToNull(f.bartender()), blankToNull(f.notice()),
                f.featuredWeight() == null ? 0.0 : f.featuredWeight(), hoursJson(f), id);
    }

    /** 파트너(사장님)가 직접 고칠 수 있는 칸만. 이름·주소·노출 순서·파트너 여부는 운영팀만 바꾼다. */
    @Transactional
    public void updateByPartner(long id, String tagline, String description, String heroImage, String notice,
                                String priceBand, String seating, String bartender, String signature,
                                List<String> moods, String phone) {
        jdbc.update(
                "UPDATE bar SET tagline=?, description=?, hero_image=?, notice=?, price_band=?, seating=?, bartender=?, " +
                "signature=?, moods=?::jsonb, phone=?, updated_at=now() WHERE id=?",
                blankToNull(tagline), blankToNull(description), blankToNull(heroImage), blankToNull(notice),
                blankToNull(priceBand), blankToNull(seating), blankToNull(bartender), blankToNull(signature),
                toJson(moods), blankToNull(phone), id);
    }

    private static void validate(BarForm f) {
        if (f.nameKo() == null || f.nameKo().isBlank()) throw new IllegalArgumentException("바 이름(한글)을 입력해 주세요");
        if (f.address() == null || f.address().isBlank()) throw new IllegalArgumentException("주소를 입력해 주세요");
        if (f.lat() == null || f.lng() == null || (f.lat() == 0 && f.lng() == 0)) {
            throw new IllegalArgumentException("위치가 비어 있어요. '주소로 위치 찾기'를 눌러 주세요");
        }
        if (f.lat() < 33 || f.lat() > 39 || f.lng() < 124 || f.lng() > 132) {
            throw new IllegalArgumentException("위치가 한국 밖이에요. 위도·경도를 확인해 주세요");
        }
        if (f.notice() != null && f.notice().length() > 300) throw new IllegalArgumentException("공지는 300자까지 쓸 수 있어요");
        if (f.tagline() != null && f.tagline().length() > 120) throw new IllegalArgumentException("한 줄 소개는 120자까지 쓸 수 있어요");
    }

    private static String toJson(List<String> tags) {
        if (tags == null) return "[]";
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(
                    tags.stream().map(String::strip).filter(t -> !t.isEmpty()).distinct().toList());
        } catch (Exception e) {
            return "[]";
        }
    }

    // ─────────────────────────── 메뉴 카테고리 / 아이템 ───────────────────────────

    public List<Map<String, Object>> listCategories(long barId) {
        return jdbc.queryForList(
                "SELECT id, name_ko, name_en, priority FROM bar_menu_category WHERE bar_id = ? ORDER BY priority, id", barId);
    }

    public List<Map<String, Object>> listItems(long barId) {
        return jdbc.queryForList(
                "SELECT i.id, i.name, i.name_en, i.price, i.price_amount, i.is_available, " +
                "  c.name_ko AS category FROM bar_menu_item i " +
                "LEFT JOIN bar_menu_category c ON c.id = i.category_id " +
                "WHERE i.bar_id = ? ORDER BY i.priority, i.id", barId);
    }

    public long createCategory(long barId, String nameKo, String nameEn, double priority) {
        return jdbc.queryForObject(
                "INSERT INTO bar_menu_category (bar_id, name_ko, name_en, priority) VALUES (?, ?, ?, ?) RETURNING id",
                Long.class, barId, nameKo, blankToNull(nameEn), priority);
    }

    public long createItem(long barId, Long categoryId, String name, String nameEn,
                           String price, String description, boolean available) {
        Integer priceAmount = parsePrice(price);
        return jdbc.queryForObject(
                "INSERT INTO bar_menu_item (bar_id, category_id, name, name_en, price, price_amount, description, is_available) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?) RETURNING id",
                Long.class, barId, categoryId, name, blankToNull(nameEn), price, priceAmount,
                blankToNull(description), available);
    }

    public void updateItem(long itemId, String name, String nameEn, String price,
                           String description, boolean available) {
        jdbc.update(
                "UPDATE bar_menu_item SET name=?, name_en=?, price=?, price_amount=?, description=?, " +
                "is_available=?, updated_at=now() WHERE id=?",
                name, blankToNull(nameEn), price, parsePrice(price), blankToNull(description), available, itemId);
    }

    public void deleteItem(long itemId) {
        jdbc.update("DELETE FROM bar_menu_item WHERE id = ?", itemId);
    }

    /** "18,000원" / "시가" → 18000 / null. 정렬·priceBand 산출용. */
    private Integer parsePrice(String price) {
        if (price == null) return null;
        String digits = price.replaceAll("[^0-9]", "");
        return digits.isEmpty() ? null : Integer.valueOf(digits);
    }

    // ─────────────────────────── QR 플래카드 발급 / 회전 ───────────────────────────

    public List<Map<String, Object>> listPlacards(long barId) {
        return jdbc.queryForList(
                "SELECT id, key_version, label, issued_at, revoked_at, scan_count " +
                "FROM bar_qr_placard WHERE bar_id = ? ORDER BY key_version DESC", barId);
    }

    public Map<String, Object> getActivePlacard(long barId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, key_version, secret, label FROM bar_qr_placard " +
                "WHERE bar_id = ? AND revoked_at IS NULL ORDER BY key_version DESC LIMIT 1", barId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    /**
     * 새 플래카드 발급. 기존 활성 플래카드가 있으면 폐기(revoke)하고 key_version 을 +1 한다(회전).
     * @return 새 key_version
     */
    @Transactional
    public int issueOrRotatePlacard(long barId, String label) {
        Integer maxVersion = jdbc.queryForObject(
                "SELECT COALESCE(MAX(key_version), 0) FROM bar_qr_placard WHERE bar_id = ?", Integer.class, barId);
        int nextVersion = (maxVersion == null ? 0 : maxVersion) + 1;

        // 기존 활성 플래카드 전부 폐기 (인쇄물 무효화)
        jdbc.update("UPDATE bar_qr_placard SET revoked_at = now() WHERE bar_id = ? AND revoked_at IS NULL", barId);

        String secret = randomSecret();
        jdbc.update(
                "INSERT INTO bar_qr_placard (bar_id, key_version, secret, label) VALUES (?, ?, ?, ?)",
                barId, nextVersion, secret, blankToNull(label));
        return nextVersion;
    }

    /**
     * 표시용 QR 페이로드. s4 스캔 계약과 동일:
     * {slug}.{keyVersion}.{base64url(HMAC-SHA256(secret, "slug|keyVersion"))}
     */
    public String buildPayload(String slug, int keyVersion, String secret) {
        String sig = hmacBase64Url(secret, slug + "|" + keyVersion);
        return slug + "." + keyVersion + "." + sig;
    }

    private String randomSecret() {
        byte[] b = new byte[24];
        RANDOM.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    private String hmacBase64Url(String secret, String message) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] out = mac.doFinal(message.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(out);
        } catch (Exception e) {
            throw new IllegalStateException("HMAC 계산 실패", e);
        }
    }

    // ─────────────────────────── 채팅 신고 큐 ───────────────────────────

    /** 미처리(아직 VISIBLE) 신고 메시지 목록. 최초 신고 시각 오름차순(오래된 것 먼저 = SLA 위험). */
    public List<Map<String, Object>> listOpenReports() {
        return jdbc.queryForList(
                "SELECT m.id, b.slug, b.name_ko AS bar_name, m.author_ref, m.content, m.report_count, " +
                "  MIN(r.created_at) AS first_reported, " +
                "  EXTRACT(EPOCH FROM (now() - MIN(r.created_at)))/3600.0 AS hours_open, " +
                "  string_agg(DISTINCT r.reason, ', ') AS reasons " +
                "FROM bar_chat_message m " +
                "JOIN bar b ON b.id = m.bar_id " +
                "JOIN bar_chat_report r ON r.message_id = m.id " +
                "WHERE m.status = 'VISIBLE' " +
                "GROUP BY m.id, b.slug, b.name_ko, m.author_ref, m.content, m.report_count " +
                "ORDER BY first_reported ASC");
    }

    public Map<String, Object> getMessage(long messageId) {
        return jdbc.queryForMap("SELECT id, bar_id, author_ref, content, status FROM bar_chat_message WHERE id = ?", messageId);
    }

    /** 메시지 숨김 처리. */
    public void hideMessage(long messageId) {
        jdbc.update("UPDATE bar_chat_message SET status='HIDDEN', hidden_reason='ADMIN_HIDE' " +
                "WHERE id=? AND status='VISIBLE'", messageId);
    }

    /** 해당 바에서 그 작성자의 VISIBLE 메시지 전부 숨김(작성자 차단). @return 숨긴 건수 */
    public int blockAuthorInBar(long barId, String authorRef) {
        return jdbc.update("UPDATE bar_chat_message SET status='HIDDEN', hidden_reason='ADMIN_BLOCK_AUTHOR' " +
                "WHERE bar_id=? AND author_ref=? AND status='VISIBLE'", barId, authorRef);
    }

    private String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s;
    }
}
