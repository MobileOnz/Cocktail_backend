package com.application.domain.drink.dto;

/** cocktailId 와 customName 중 하나는 있어야 한다. barSlug 가 없으면 집에서 마신 잔. */
public record DrinkLogCreateRequest(
        String barSlug,
        Long cocktailId,
        String customName,
        Integer rating,
        String photoUrl,
        String memo
) {}
