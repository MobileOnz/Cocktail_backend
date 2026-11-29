package com.application.domain.bar.support;

import com.application.domain.bar.entity.Bar;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * "처음 가는 날" 문답. 인스타 피드에서는 찾기 어려운, 처음 가는 손님이 실제로 묻는 것만 답한다.
 * 앱의 src/lib/barFirstVisit.ts 와 같은 규칙이다(둘을 함께 고친다). 값이 없는 질문은 내보내지 않는다.
 */
public final class BarFirstVisit {

    private BarFirstVisit() {}

    public record Qa(String q, String a) {}

    /** 무드 태그 → 문장에 들어갈 말. 없는 태그는 그대로 쓴다. */
    static final Map<String, String> MOOD_PHRASE = Map.of(
            "조용한 대화", "조용히 이야기 나누기",
            "혼술", "혼자 한잔하기",
            "활기찬", "떠들썩한 밤",
            "입문 환영", "칵테일이 처음인 날",
            "음악", "음악 들으며 마시기",
            "단체", "여럿이 가기",
            "늦은 밤", "늦은 밤 한잔",
            "루프탑", "루프탑에서 한잔");

    public static List<Qa> of(Bar b) {
        List<Qa> out = new ArrayList<>();
        String seating = blank(b.getSeating()) ? null : b.getSeating().strip();
        Boolean solo = b.getSoloFriendly();
        if (Boolean.TRUE.equals(solo)) {
            out.add(new Qa("혼자 가도 되나요?", seating != null ? "네. " + seating + "이라 혼자 앉기 편해요." : "네, 혼자 오는 손님도 편하게 앉아요."));
        } else if (Boolean.FALSE.equals(solo)) {
            out.add(new Qa("혼자 가도 되나요?", "둘 이상이 더 편한 곳이에요." + (seating != null ? " " + seating + "." : "")));
        } else if (seating != null) {
            out.add(new Qa("자리는 어때요?", seating + "."));
        }
        if (!blank(b.getPriceBand())) {
            out.add(new Qa("얼마쯤 들어요?", b.getPriceBand().strip() + " 정도예요."));
        }
        if (!blank(b.getSignature())) {
            out.add(new Qa("뭘 마시면 좋을까요?", "처음이라면 " + b.getSignature().strip() + "부터요."));
        }
        String mood = moodSentence(b.getMoods(), b.getStyles());
        if (mood != null) {
            out.add(new Qa("어떤 분위기예요?", mood));
        }
        return out;
    }

    static String moodSentence(List<String> moods, List<String> styles) {
        List<String> m = moods == null ? List.of() : moods.stream().limit(2).map(x -> MOOD_PHRASE.getOrDefault(x, x)).toList();
        List<String> s = styles == null ? List.of() : styles.stream().limit(2).toList();
        if (m.isEmpty() && s.isEmpty()) return null;
        StringBuilder sb = new StringBuilder();
        if (!m.isEmpty()) sb.append(String.join(", ", m)).append("에 좋아요.");
        if (!s.isEmpty()) sb.append(sb.length() > 0 ? " " : "").append(String.join(", ", s)).append(" 쪽을 잘해요.");
        return sb.toString();
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
