package com.application.domain.admin.controller;

import com.application.common.exception.custom.CustomApiException;
import com.application.common.upload.ImageStorage;
import com.application.domain.admin.service.AuditLogService;
import com.application.domain.admin.service.Geocoder;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;
import java.util.Set;

/**
 * 어드민 사진 업로드 · 주소→좌표. onz-admin.js 가 fetch 로 부른다 (세션 + CSRF 헤더).
 * 파트너 계정도 자기 바 사진을 올려야 해서 ADMIN·PARTNER 둘 다 연다 (SecurityConfig).
 */
@RestController
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AdminUploadController {

    private static final Set<String> ALLOWED = Set.of("bars", "articles", "misc");

    private final ImageStorage storage;
    private final Geocoder geocoder;
    private final AuditLogService audit;

    @PostMapping("/uploads")
    public ResponseEntity<Map<String, String>> upload(@RequestParam("file") MultipartFile file,
                                                      @RequestParam(defaultValue = "misc") String subdir) {
        String dir = ALLOWED.contains(subdir) ? subdir : "misc";
        try {
            String url = storage.store(file, dir);
            audit.log("UPLOAD", "image", null, null, Map.of("url", url));
            return ResponseEntity.ok(Map.of("url", url));
        } catch (CustomApiException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/geocode")
    public ResponseEntity<Map<String, Object>> geocode(@RequestParam("q") String q) {
        return geocoder.lookup(q)
                .<ResponseEntity<Map<String, Object>>>map(r -> ResponseEntity.ok(Map.of("lat", r.lat(), "lng", r.lng(), "label", r.label())))
                .orElseGet(() -> ResponseEntity.ok(Map.of("error", "좌표를 찾지 못했어요. 도로명 주소로 바꿔 보거나 직접 입력해 주세요")));
    }
}
