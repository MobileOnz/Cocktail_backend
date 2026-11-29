package com.application.domain.bar.controller;

import com.application.domain.bar.entity.Bar;
import com.application.domain.bar.repository.BarRepository;
import com.application.domain.bar.support.BarFirstVisit;
import com.application.domain.bar.support.BarHours;
import com.application.domain.bar.support.BarShareEvents;
import com.application.domain.bar.support.BarShareLinks;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import java.time.LocalDateTime;
import java.time.ZoneId;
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
    private final BarShareEvents events;

    @Value("${onz.app-version.ios.store-url:https://apps.apple.com/kr/app/onz/id6744957084}")
    private String iosStoreUrl;

    @Value("${onz.app-version.android.store-url:https://play.google.com/store/apps/details?id=com.cocktail_front}")
    private String androidStoreUrl;

    /**
     * 공유 페이지의 버튼. 어디로 갔는지 세고(사장님 화면 '공유 링크로 온 손님') 목적지로 보낸다.
     * to=app|ios|android 외의 값은 공유 페이지로 되돌린다(열린 리다이렉트를 만들지 않는다).
     */
    @GetMapping("/b/{slug}/go")
    public String go(@PathVariable String slug, @RequestParam(required = false) String to,
                     @RequestHeader(value = "User-Agent", required = false) String ua) {
        Bar bar = barRepository.findBySlugAndStatus(slug, "ACTIVE")
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        String kind = to == null ? "" : to.toUpperCase(java.util.Locale.ROOT);
        String target = switch (kind) {
            case "APP" -> "onzcocktail://bar/" + bar.getSlug();
            case "IOS" -> iosStoreUrl;
            case "ANDROID" -> androidStoreUrl;
            default -> null;
        };
        if (target == null) return "redirect:/b/" + bar.getSlug();
        events.record(bar.getId(), kind, ua);
        return "redirect:" + target;
    }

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
    public String page(@PathVariable String slug, Model model,
                       @RequestHeader(value = "User-Agent", required = false) String ua) {
        Bar bar = barRepository.findBySlugAndStatus(slug, "ACTIVE")
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        events.record(bar.getId(), "VIEW", ua);
        model.addAttribute("bar", bar);
        model.addAttribute("open", BarHours.of(bar.getHours(), LocalDateTime.now(ZoneId.of("Asia/Seoul"))));
        model.addAttribute("firstVisit", BarFirstVisit.of(bar));
        // 같은 동네의 다른 바 수 — "이 동네에 n곳 더 있어요"로 앱 설치 이유를 준다
        long neighbors = bar.getArea() == null ? 0 : barRepository
                .findByStatusOrderByFeaturedWeightDesc("ACTIVE", PageRequest.of(0, 500)).stream()
                .filter(o -> !o.getId().equals(bar.getId()) && bar.getArea().equals(o.getArea())).count();
        model.addAttribute("neighbors", neighbors);
        model.addAttribute("shareUrl", shareLinks.forSlug(slug));
        model.addAttribute("appUrl", "onzcocktail://bar/" + slug);
        model.addAttribute("iosStoreUrl", iosStoreUrl);
        model.addAttribute("androidStoreUrl", androidStoreUrl);
        return "share/bar";
    }
}
