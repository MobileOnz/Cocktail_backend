package com.application.domain.admin.controller;

import com.application.domain.admin.entity.AdminUser;
import com.application.domain.admin.repository.AdminUserRepository;
import com.application.domain.admin.service.AdminBarService;
import com.application.domain.admin.service.AuditLogService;
import com.application.domain.admin.service.PartnerStatsService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.security.Principal;
import java.util.List;
import java.util.Map;

/**
 * 바 사장님 화면 (ROLE_PARTNER). 바는 로그인한 계정의 admin_user.bar_id 로만 정해진다 —
 * 요청 파라미터로 바를 고르지 않으므로 남의 바를 볼 수 없다.
 */
@Controller
@RequestMapping("/admin/partner")
@RequiredArgsConstructor
public class AdminPartnerController {

    private final AdminUserRepository users;
    private final AdminBarService bars;
    private final PartnerStatsService stats;
    private final AuditLogService audit;

    @GetMapping
    public String home(Principal principal, Model model) {
        long barId = barIdOf(principal);
        Map<String, Object> bar = bars.getBar(barId);
        model.addAttribute("bar", bar);
        model.addAttribute("summary", stats.summary(barId));
        model.addAttribute("topDrinks", stats.topDrinks(barId));
        model.addAttribute("ageMix", stats.ageMix(barId));
        model.addAttribute("photos", stats.recentPhotos(barId));
        model.addAttribute("moodChoices", bars.moodChoices());
        model.addAttribute("selectedMoods", jsonList(bar.get("moods")));
        return "admin/partner/home";
    }

    @PostMapping
    public String update(Principal principal,
                         @RequestParam(required = false) String tagline,
                         @RequestParam(required = false) String description,
                         @RequestParam(required = false) String heroImage,
                         @RequestParam(required = false) String notice,
                         @RequestParam(required = false) String priceBand,
                         @RequestParam(required = false) String seating,
                         @RequestParam(required = false) String bartender,
                         @RequestParam(required = false) String signature,
                         @RequestParam(required = false) List<String> moods,
                         @RequestParam(required = false) String phone,
                         Model model) {
        long barId = barIdOf(principal);
        if (notice != null && notice.length() > 300) return err(model, "공지는 300자까지 쓸 수 있어요");
        if (tagline != null && tagline.length() > 120) return err(model, "한 줄 소개는 120자까지 쓸 수 있어요");
        bars.updateByPartner(barId, tagline, description, heroImage, notice, priceBand, seating, bartender,
                signature, moods, phone);
        audit.log("PARTNER_UPDATE", "bar", barId, null, Map.of("notice", String.valueOf(notice)));
        model.addAttribute("msg", "저장했어요. 앱에는 바로 반영돼요");
        return "admin/fragments/result :: ok";
    }

    private long barIdOf(Principal principal) {
        AdminUser user = users.findByUsername(principal.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
        if (user.getBarId() == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "연결된 바가 없어요. 운영팀에 문의해 주세요");
        }
        return user.getBarId();
    }

    private String err(Model model, String msg) {
        model.addAttribute("msg", msg);
        return "admin/fragments/result :: err";
    }

    private static List<String> jsonList(Object v) {
        if (v == null) return List.of();
        try {
            return List.of(new com.fasterxml.jackson.databind.ObjectMapper().readValue(v.toString(), String[].class));
        } catch (Exception e) {
            return List.of();
        }
    }
}
