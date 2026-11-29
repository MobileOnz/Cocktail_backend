package com.application.domain.drink.dto;

import java.time.OffsetDateTime;

/**
 * FE: `DrinkLog` (src/types/api.ts). camelCase 그대로 내려간다.
 * createdAt 은 시간대를 붙여 보낸다(…+09:00 / …Z). API 컨테이너가 UTC 로 돌면 시간대 없는 값을
 * 앱이 한국 시간으로 읽어 9시간 어긋난다 — 밤 12시 전후 기록이 전날로 보였다.
 */
public record DrinkLogDto(
        Long id,
        String barSlug,
        String barName,
        Long cocktailId,
        String cocktailName,
        String cocktailImage,
        Integer rating,
        String photoUrl,
        String memo,
        boolean verified,
        boolean mine,
        OffsetDateTime createdAt
) {}
