package com.application.domain.drink.dto;

import java.util.List;

/** FE 는 nextCursor === null 로 끝을 판정한다 (VisitPageDto 와 같은 모양). */
public record DrinkLogPageDto(List<DrinkLogDto> items, Long nextCursor, long total) {}
