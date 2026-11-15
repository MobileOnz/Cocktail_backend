package com.application.domain.magazine.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AdminStoryDefaultLabelTest {

    @Test
    void 글_종류마다_비워둔_소분류의_기본_라벨이_있다() {
        assertThat(AdminStoryService.DEFAULT_LABELS.keySet()).containsExactlyInAnyOrderElementsOf(AdminStoryService.KINDS.keySet());
        assertThat(AdminStoryService.DEFAULT_LABELS.get("BAR_PICK")).isEqualTo("탐방기");
        assertThat(AdminStoryService.DEFAULT_LABELS.get("BAR_STORY")).isEqualTo("바텐더 노트");
    }
}
