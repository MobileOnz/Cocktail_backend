package com.application.domain.admin.controller;

import com.application.common.qr.QrCodes;
import com.application.domain.admin.service.AdminBarService;
import com.application.domain.bar.support.BarShareLinks;
import com.application.domain.admin.service.AuditLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 관리자 QR 플래카드 발급/회전 (T-19).
 *
 * <p>QR 에는 원시 페이로드가 아니라 링크 {@code {base}/v/{slug}?k={keyVersion}&s={sig}} 를 넣는다(2026-11-15).
 * 앱 스캐너(QrScanScreen.extractPayload)는 링크에서 slug·k·s 를 꺼내 원시 페이로드로 되돌리므로
 * 서명·신뢰모델은 그대로다. 앱 밖에서 휴대폰 카메라로 찍은 손님은 /v/{slug} 가 바 공유 페이지로
 * 넘겨 준다 — 원시 페이로드였다면 알 수 없는 글자만 보였다.</p>
 *
 * <p>회전(rotate) = 기존 활성 플래카드 revoke + key_version+1 + 새 secret. 인쇄된 옛 QR 은
 * key_version 불일치로 즉시 무효화된다.</p>
 */
@Controller
@RequestMapping("/admin/bars/{barId}/qr")
@RequiredArgsConstructor
public class AdminQrController {

    private final AdminBarService bars;
    private final AuditLogService audit;
    private final BarShareLinks links;

    @GetMapping
    public String list(@PathVariable long barId, Model model) {
        populate(barId, model);
        return "admin/qr/list";
    }

    /** 발급 또는 회전(둘 다 동일 진입점 — 활성본이 있으면 회전). */
    @PostMapping("/rotate")
    public String rotate(@PathVariable long barId,
                         @RequestParam(required = false) String label,
                         Model model) {
        int newVersion = bars.issueOrRotatePlacard(barId, label);
        audit.log("ROTATE", "bar_qr_placard", barId, null,
                Map.of("barId", barId, "newKeyVersion", newVersion));
        populate(barId, model);
        return "admin/qr/list :: activeBlock";
    }

    /** 인쇄용 플래카드 (브라우저 인쇄 → PDF). */
    @GetMapping("/placard")
    public String placard(@PathVariable long barId, Model model) {
        populate(barId, model);
        return "admin/qr/placard";
    }

    private void populate(long barId, Model model) {
        Map<String, Object> bar = bars.getBar(barId);
        Map<String, Object> active = bars.getActivePlacard(barId);
        model.addAttribute("bar", bar);
        model.addAttribute("placards", bars.listPlacards(barId));
        model.addAttribute("active", active);
        if (active != null) {
            String payload = bars.buildPayload(
                    String.valueOf(bar.get("slug")),
                    ((Number) active.get("key_version")).intValue(),
                    String.valueOf(active.get("secret")));
            model.addAttribute("payload", payload);
            String qrUrl = links.forScan(payload);
            model.addAttribute("qrUrl", qrUrl);
            model.addAttribute("qrImage", QrCodes.pngDataUri(qrUrl, 640));
        }
    }
}
