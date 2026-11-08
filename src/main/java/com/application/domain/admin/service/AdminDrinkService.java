package com.application.domain.admin.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/** 마신 잔 체크인 모더레이션. 신고된 사진을 숨기거나 지운다 (앱스토어 UGC 요건). */
@Service
@RequiredArgsConstructor
public class AdminDrinkService {

    private final JdbcTemplate jdbc;

    private static final String SELECT =
            "SELECT d.id, d.created_at, d.rating, d.photo_url, d.memo, d.verified, d.status, d.report_count, " +
            "  COALESCE(d.custom_name, c.kor_name) AS drink_name, b.name_ko AS bar_name, b.slug AS bar_slug, " +
            "  m.nickname, (SELECT string_agg(r.reason, ' / ') FROM drink_log_report r WHERE r.drink_log_id = d.id) AS reasons " +
            "FROM drink_log d " +
            "LEFT JOIN cocktail c ON c.id = d.cocktail_id " +
            "LEFT JOIN bar b ON b.id = d.bar_id " +
            "LEFT JOIN member m ON m.id = d.member_id ";

    /** filter: all | reported | hidden */
    public List<Map<String, Object>> list(String filter) {
        String where = switch (filter == null ? "all" : filter) {
            case "reported" -> "WHERE d.report_count > 0 ";
            case "hidden" -> "WHERE d.status = 'HIDDEN' ";
            default -> "";
        };
        return jdbc.queryForList(SELECT + where + "ORDER BY d.id DESC LIMIT 200");
    }

    public Map<String, Object> counts() {
        return jdbc.queryForMap(
                "SELECT COUNT(*) AS total, " +
                "  COUNT(*) FILTER (WHERE report_count > 0) AS reported, " +
                "  COUNT(*) FILTER (WHERE status = 'HIDDEN') AS hidden, " +
                "  COUNT(*) FILTER (WHERE created_at > now() - interval '7 days') AS week " +
                "FROM drink_log");
    }

    public void setStatus(long id, String status) {
        jdbc.update("UPDATE drink_log SET status = ? WHERE id = ?", status, id);
    }

    public void delete(long id) {
        jdbc.update("DELETE FROM drink_log WHERE id = ?", id);
    }
}
