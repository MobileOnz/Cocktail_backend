package com.application.domain.admin.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * 사장님 화면 통계. "온즈가 손님을 데려오는가"를 사장님이 직접 확인하는 숫자 — 2단계 유료화의 근거.
 * 연령대 분포는 {@value #MIN_PEOPLE}명 이상일 때만 보여준다(개인을 특정하지 못하게).
 */
@Service
@RequiredArgsConstructor
public class PartnerStatsService {

    static final int MIN_PEOPLE = 5;

    private final JdbcTemplate jdbc;

    public Map<String, Object> summary(long barId) {
        return jdbc.queryForMap(
                "SELECT " +
                " (SELECT COUNT(*) FROM drink_log WHERE bar_id = ? AND verified AND created_at > now() - interval '7 days') AS verified_7d, " +
                " (SELECT COUNT(*) FROM drink_log WHERE bar_id = ? AND verified AND created_at > now() - interval '30 days') AS verified_30d, " +
                " (SELECT COUNT(*) FROM drink_log WHERE bar_id = ? AND created_at > now() - interval '30 days') AS logs_30d, " +
                " (SELECT COUNT(*) FROM drink_log WHERE bar_id = ?) AS logs_total, " +
                " (SELECT COUNT(DISTINCT member_id) FROM bar_visit_session WHERE bar_id = ? AND issued_at > now() - interval '30 days') AS qr_visitors_30d, " +
                " (SELECT COUNT(*) FROM bar_visit WHERE bar_id = ?) AS saved_visits, " +
                " (SELECT COUNT(*) FROM bar_share_event WHERE bar_id = ? AND kind = 'VIEW' AND created_at > now() - interval '30 days') AS share_views_30d, " +
                " (SELECT COUNT(*) FROM bar_share_event WHERE bar_id = ? AND kind <> 'VIEW' AND created_at > now() - interval '30 days') AS share_taps_30d",
                barId, barId, barId, barId, barId, barId, barId, barId);
    }

    public List<Map<String, Object>> topDrinks(long barId) {
        return jdbc.queryForList(
                "SELECT COALESCE(d.custom_name, c.kor_name) AS name, COUNT(*) AS cnt, ROUND(AVG(d.rating)::numeric, 1) AS avg_rating " +
                "FROM drink_log d LEFT JOIN cocktail c ON c.id = d.cocktail_id " +
                "WHERE d.bar_id = ? AND d.created_at > now() - interval '30 days' " +
                "GROUP BY 1 ORDER BY cnt DESC LIMIT 5", barId);
    }

    /** 최근 30일 이 바에 기록을 남기거나 QR 로 들어온 손님의 연령대. 5명 미만이면 빈 목록. */
    public List<Map<String, Object>> ageMix(long barId) {
        String people =
                "SELECT member_id FROM drink_log WHERE bar_id = ? AND created_at > now() - interval '30 days' " +
                "UNION SELECT member_id FROM bar_visit_session WHERE bar_id = ? AND issued_at > now() - interval '30 days'";
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM (" + people + ") p", Integer.class, barId, barId);
        if (n == null || n < MIN_PEOPLE) return List.of();
        return jdbc.queryForList(
                "SELECT COALESCE(m.age_range, '모름') AS age_range, COUNT(*) AS cnt FROM member m " +
                "WHERE m.id IN (" + people + ") GROUP BY 1 ORDER BY 1", barId, barId);
    }

    public List<Map<String, Object>> recentPhotos(long barId) {
        return jdbc.queryForList(
                "SELECT d.photo_url, COALESCE(d.custom_name, c.kor_name) AS name, d.rating, d.created_at " +
                "FROM drink_log d LEFT JOIN cocktail c ON c.id = d.cocktail_id " +
                "WHERE d.bar_id = ? AND d.status = 'VISIBLE' AND d.photo_url IS NOT NULL " +
                "ORDER BY d.id DESC LIMIT 8", barId);
    }
}
