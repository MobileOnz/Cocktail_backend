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

    /**
     * 매장 QR 에 넣는 링크. payload 는 {slug}.{keyVersion}.{sig}.
     * 앱은 slug·k·s 를 다시 붙여 원시 페이로드로 검증하고, 앱 밖 카메라는 /v/{slug} → 공유 페이지로 간다.
     */
    public String forScan(String payload) {
        String[] p = payload.split("\\.", 3);
        if (p.length != 3) {
            throw new IllegalArgumentException("QR 페이로드 형식이 아닙니다");
        }
        return base + "/v/" + p[0] + "?k=" + p[1] + "&s=" + p[2];
    }
}
