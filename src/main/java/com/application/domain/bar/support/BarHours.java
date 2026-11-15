package com.application.domain.bar.support;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 영업시간 → "지금 열려 있어요" 한 줄. 앱의 src/lib/barHours.ts 와 같은 규칙이다(둘을 함께 고친다).
 *
 * <p>hours 는 {"mon":"19:00-02:00","sun":"closed"}. 끝 시각이 시작보다 작거나 같으면 다음 날 새벽까지로 본다.
 * 그래서 월요일 새벽 1시는 '일요일 영업'의 연장일 수 있다 — 전날 것을 먼저 본다.
 */
public final class BarHours {

    private BarHours() {}

    private static final List<String> KEYS = List.of("mon", "tue", "wed", "thu", "fri", "sat", "sun");

    public enum State { OPEN, LATER_TODAY, CLOSED_TODAY, UNKNOWN }

    public record Status(State state, String label) {}

    public static Status of(Map<String, String> hours, LocalDateTime now) {
        if (hours == null || hours.isEmpty()) return new Status(State.UNKNOWN, null);
        int minute = now.getHour() * 60 + now.getMinute();
        String today = key(now.getDayOfWeek());
        String yesterday = key(now.getDayOfWeek().minus(1));

        int[] y = parse(hours.get(yesterday));
        if (y != null && y[1] <= y[0] && minute < y[1]) {
            return new Status(State.OPEN, clock(y[1]) + "까지 열어요");
        }
        String raw = hours.get(today);
        if (raw == null) return new Status(State.UNKNOWN, null);
        if ("closed".equals(raw)) return new Status(State.CLOSED_TODAY, "오늘은 쉬어요");
        int[] t = parse(raw);
        if (t == null) return new Status(State.UNKNOWN, null);
        boolean overnight = t[1] <= t[0];
        if (minute >= t[0] && (overnight || minute < t[1])) {
            return new Status(State.OPEN, clock(t[1]) + "까지 열어요");
        }
        if (minute < t[0]) return new Status(State.LATER_TODAY, "오늘 " + clock(t[0]) + "에 열어요");
        return new Status(State.CLOSED_TODAY, "오늘 영업은 끝났어요");
    }

    private static String key(DayOfWeek d) {
        return KEYS.get(d.getValue() - 1);
    }

    /** "19:00-02:00" → {1140, 120}. 형식이 아니면 null. */
    static int[] parse(String s) {
        if (s == null || !s.matches("\\d{2}:\\d{2}-\\d{2}:\\d{2}")) return null;
        int a = Integer.parseInt(s.substring(0, 2)) * 60 + Integer.parseInt(s.substring(3, 5));
        int b = Integer.parseInt(s.substring(6, 8)) * 60 + Integer.parseInt(s.substring(9, 11));
        return new int[]{a, b % (24 * 60) == 0 && b != 0 ? 24 * 60 : b};
    }

    /** 1140 → "저녁 7시", 120 → "새벽 2시", 1440/0 → "자정", 90 → "새벽 1시 30분". */
    static String clock(int minutes) {
        int m = minutes % (24 * 60);
        if (m == 0) return "자정";
        int h = m / 60, mm = m % 60;
        String part;
        int hh;
        if (h < 6) { part = "새벽"; hh = h; }
        else if (h < 12) { part = "오전"; hh = h; }
        else if (h == 12) { part = "낮"; hh = 12; }
        else if (h < 18) { part = "오후"; hh = h - 12; }
        else { part = "저녁"; hh = h - 12; }
        if (h >= 21) part = "밤";
        return part + " " + hh + "시" + (mm > 0 ? " " + mm + "분" : "");
    }
}
