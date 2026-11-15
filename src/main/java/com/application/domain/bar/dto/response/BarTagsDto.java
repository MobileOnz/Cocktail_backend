package com.application.domain.bar.dto.response;

import java.util.List;

/** GET /api/v2/bars/moods — 바 탭 무드·스타일 칩 재료(#149). count 내림차순. */
public record BarTagsDto(List<TagCount> moods, List<TagCount> styles, List<TagCount> areas) {
    public record TagCount(String name, long count) {}
}
