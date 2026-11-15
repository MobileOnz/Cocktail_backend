package com.application.domain.bar.support;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class BarHoursTest {

    // 2026-11-16 은 월요일
    private static LocalDateTime mon(int h, int m) { return LocalDateTime.of(2026, 11, 16, h, m); }

    private final Map<String, String> hours = Map.of(
            "sun", "18:00-02:00", "mon", "19:00-02:00", "tue", "closed");

    @Test
    void 영업_중이면_닫는_시각을_말한다() {
        assertThat(BarHours.of(hours, mon(21, 0))).isEqualTo(new BarHours.Status(BarHours.State.OPEN, "새벽 2시까지 열어요"));
    }

    @Test
    void 자정_넘어_새벽은_전날_영업으로_본다() {
        assertThat(BarHours.of(hours, mon(1, 30)).state()).isEqualTo(BarHours.State.OPEN);   // 일요일 18-02 의 연장
        assertThat(BarHours.of(hours, LocalDateTime.of(2026, 11, 17, 1, 0)).label()).isEqualTo("새벽 2시까지 열어요"); // 월요일 19-02 의 연장(화요일은 쉼)
    }

    @Test
    void 열기_전_쉬는_날_끝난_뒤() {
        assertThat(BarHours.of(hours, mon(15, 0)).label()).isEqualTo("오늘 저녁 7시에 열어요");
        assertThat(BarHours.of(hours, LocalDateTime.of(2026, 11, 17, 20, 0)).label()).isEqualTo("오늘은 쉬어요");
        assertThat(BarHours.of(Map.of("mon", "18:00-23:00"), mon(23, 30)).label()).isEqualTo("오늘 영업은 끝났어요");
    }

    @Test
    void 정보가_없으면_아무것도_말하지_않는다() {
        assertThat(BarHours.of(null, mon(21, 0)).state()).isEqualTo(BarHours.State.UNKNOWN);
        assertThat(BarHours.of(Map.of("tue", "19:00-02:00"), mon(21, 0)).state()).isEqualTo(BarHours.State.UNKNOWN);
    }

    @Test
    void 시각을_한국어로() {
        assertThat(BarHours.clock(0)).isEqualTo("자정");
        assertThat(BarHours.clock(24 * 60)).isEqualTo("자정");
        assertThat(BarHours.clock(90)).isEqualTo("새벽 1시 30분");
        assertThat(BarHours.clock(22 * 60)).isEqualTo("밤 10시");
        assertThat(BarHours.clock(12 * 60)).isEqualTo("낮 12시");
    }

    @Test
    void 링크_미리보기_봇은_세지_않는다() {
        assertThat(BarShareEvents.isBot("facebookexternalhit/1.1")).isTrue();
        assertThat(BarShareEvents.isBot("Mozilla/5.0 (compatible; kakaotalk-scrap/1.0)")).isTrue();
        assertThat(BarShareEvents.isBot(null)).isTrue();
        assertThat(BarShareEvents.isBot("Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) Instagram 300.0")).isFalse();
    }
}
