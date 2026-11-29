package com.application.domain.bar.support;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Set;

/**
 * 공유 링크 집계(V30). 실패해도 페이지는 떠야 하므로 기록 오류는 삼킨다 — 통계 한 건보다
 * 손님이 바 페이지를 보는 게 중요하다.
 */
@Component
@RequiredArgsConstructor
public class BarShareEvents {

    public static final Set<String> KINDS = Set.of("VIEW", "APP", "IOS", "ANDROID");

    /** 카톡·인스타·페북 등 링크 미리보기를 만드는 봇. 사람이 연 게 아니라 세지 않는다. */
    private static final String[] BOT_MARKERS = {
            "bot", "crawler", "spider", "facebookexternalhit", "kakaotalk-scrap", "slackbot",
            "twitterbot", "discordbot", "telegrambot", "whatsapp", "preview", "headless"};

    private final JdbcTemplate jdbc;

    public static boolean isBot(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) return true;
        String ua = userAgent.toLowerCase(Locale.ROOT);
        for (String m : BOT_MARKERS) {
            if (ua.contains(m)) return true;
        }
        return false;
    }

    public void record(long barId, String kind, String userAgent) {
        if (!KINDS.contains(kind) || isBot(userAgent)) return;
        try {
            jdbc.update("INSERT INTO bar_share_event (bar_id, kind) VALUES (?, ?)", barId, kind);
        } catch (RuntimeException ignored) {
            // 집계 실패로 페이지가 깨지면 안 된다
        }
    }
}
