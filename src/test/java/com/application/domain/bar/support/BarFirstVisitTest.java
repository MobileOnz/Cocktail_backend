package com.application.domain.bar.support;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class BarFirstVisitTest {

    @Test
    void 무드와_스타일을_문장으로() {
        assertThat(BarFirstVisit.moodSentence(List.of("조용한 대화", "혼술", "데이트"), List.of("하이볼")))
                .isEqualTo("조용히 이야기 나누기, 혼자 한잔하기에 좋아요. 하이볼 쪽을 잘해요.");
        assertThat(BarFirstVisit.moodSentence(List.of(), List.of())).isNull();
        assertThat(BarFirstVisit.moodSentence(List.of("특별한 날"), null)).isEqualTo("특별한 날에 좋아요.");
    }
}
