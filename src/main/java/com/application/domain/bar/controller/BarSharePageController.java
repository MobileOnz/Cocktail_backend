package com.application.domain.bar.controller;

import com.application.domain.bar.entity.Bar;
import com.application.domain.bar.repository.BarRepository;
import com.application.domain.bar.support.BarShareLinks;
import io.swagger.v3.oas.annotations.Hidden;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

/**
 * 바 공유 페이지 (/onz/b/{slug}). 카톡·인스타로 받은 사람이 앱 없이도 보는 미리보기 + 앱 열기/설치.
 * og:* 태그가 있어 링크 미리보기 카드에 사진·이름이 뜬다.
 */
@Hidden
@Controller
@RequiredArgsConstructor
public class BarSharePageController {

    private final BarRepository barRepository;
    private final BarShareLinks shareLinks;

    @Value("${onz.app-version.ios.store-url:https://apps.apple.com/kr/app/onz/id6744957084}")
    private String iosStoreUrl;

    @Value("${onz.app-version.android.store-url:https://play.google.com/store/apps/details?id=com.cocktail_front}")
    private String androidStoreUrl;

    /**
     * 매장 QR 을 앱 밖(휴대폰 기본 카메라)에서 찍었을 때. 체크인은 앱에서만 되므로
     * 서명(k·s)은 버리고 바 공유 페이지(앱 열기·설치 버튼)로 넘긴다.
     */
    @GetMapping("/v/{slug}")
    public String scanFallback(@PathVariable String slug) {
        if (!slug.matches("[a-z0-9-]+")) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return "redirect:/b/" + slug;
    }

    @GetMapping("/b/{slug}")
    public String page(@PathVariable String slug, Model model) {
        Bar bar = barRepository.findBySlugAndStatus(slug, "ACTIVE")
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        model.addAttribute("bar", bar);
        model.addAttribute("shareUrl", shareLinks.forSlug(slug));
        model.addAttribute("appUrl", "onzcocktail://bar/" + slug);
        model.addAttribute("iosStoreUrl", iosStoreUrl);
        model.addAttribute("androidStoreUrl", androidStoreUrl);
        return "share/bar";
    }
}
