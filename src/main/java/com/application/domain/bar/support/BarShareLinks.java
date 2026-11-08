package com.application.domain.bar.support;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** 바 공유 링크. 사장님이 인스타 프로필에 거는 주소이자, 손님이 친구에게 보내는 주소. */
@Component
public class BarShareLinks {

    private final String base;

    public BarShareLinks(@Value("${onz.public-base-url:https://onz-cocktail.kr/onz}") String base) {
        this.base = base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
    }

    public String forSlug(String slug) {
        return base + "/b/" + slug;
    }
}
