package com.application.domain.admin.controller;

import com.application.domain.magazine.service.AdminStoryService;
import com.application.domain.admin.service.AuditLogService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/**
 * 뉴스 CRUD (T-18). 마크다운 본문 + 예약 발행(published_at 미래값).
 * 저장은 magazine_article(STORY) 로 간다 — 앱 상세가 매거진에서 읽기 때문(#147). news 테이블은 더 쓰지 않는다.
 * htmx: 목록 테이블을 fragment(admin/news/rows :: rows)로 부분 갱신.
 * 모든 쓰기는 CSRF(admin 체인) + ROLE_ADMIN + 감사 로그.
 */
@Controller
@RequestMapping("/admin/news")
@RequiredArgsConstructor
public class AdminNewsController {

    private final AdminStoryService content;
    private final AuditLogService audit;

    @GetMapping
    public String list(Model model) {
        model.addAttribute("newsAvailable", true);
        model.addAttribute("newsList", content.list());
        return "admin/news/list";
    }

    @GetMapping("/new")
    public String createForm(Model model) {
        model.addAttribute("news", Map.of());
        model.addAttribute("mode", "create");
        return "admin/news/form";
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable long id, Model model) {
        model.addAttribute("news", content.get(id));
        model.addAttribute("mode", "edit");
        return "admin/news/form";
    }

    @PostMapping
    public String create(@RequestParam String title,
                         @RequestParam(required = false) String summary,
                         @RequestParam(required = false) String content_,
                         @RequestParam(required = false) String videoUrl,
                         @RequestParam(defaultValue = "TREND") String category,
                         @RequestParam(required = false) String source,
                         @RequestParam(required = false) String publishedAt,
                         Model model, HttpServletRequest request, HttpServletResponse response) {
        LocalDateTime pub = parseDateTime(publishedAt);
        long id;
        try {
            id = content.create(title, summary, content_, videoUrl, category, source, pub);
        } catch (IllegalArgumentException e) {
            return formError(model, e);
        }
        audit.log("CREATE", "magazine", id, null,
                Map.of("title", title, "category", category, "publishedAt", String.valueOf(pub)));
        return backToList(request, response);
    }

    @PostMapping("/{id}")
    public String update(@PathVariable long id,
                         @RequestParam String title,
                         @RequestParam(required = false) String summary,
                         @RequestParam(required = false) String content_,
                         @RequestParam(required = false) String videoUrl,
                         @RequestParam(defaultValue = "TREND") String category,
                         @RequestParam(required = false) String source,
                         @RequestParam(required = false) String publishedAt,
                         Model model, HttpServletRequest request, HttpServletResponse response) {
        Map<String, Object> before = content.get(id);
        // 비워 두면 원래 발행일을 지킨다 — 옛 글에 영상만 붙였는데 '방금 올린 글'이 되지 않게.
        LocalDateTime pub = (publishedAt == null || publishedAt.isBlank())
                && before.get("published_at") instanceof LocalDateTime prev ? prev : parseDateTime(publishedAt);
        try {
            content.update(id, title, summary, content_, videoUrl, category, source, pub);
        } catch (IllegalArgumentException e) {
            return formError(model, e);
        }
        audit.log("UPDATE", "magazine", id, before,
                Map.of("title", title, "category", category, "publishedAt", String.valueOf(pub)));
        return backToList(request, response);
    }

    @DeleteMapping("/{id}")
    public String delete(@PathVariable long id, Model model) {
        Map<String, Object> before = content.get(id);
        content.delete(id);
        audit.log("DELETE", "magazine", id, before, null);
        return rowsFragment(model);
    }

    /** 저장되면 목록으로 보낸다(htmx 가 HX-Redirect 를 따른다) — 폼에 남아 또 눌러 글이 두 개 생기지 않게. */
    private String backToList(HttpServletRequest request, HttpServletResponse response) {
        response.setHeader("HX-Redirect", request.getContextPath() + "/admin/news");
        return "admin/news/result :: ok";
    }

    /** 입력을 고쳐야 할 때. 폼 내용은 그대로 두고 안내만 폼 아래에 띄운다. */
    private String formError(Model model, IllegalArgumentException e) {
        model.addAttribute("msg", e.getMessage());
        return "admin/news/result :: err";
    }

    private String rowsFragment(Model model) {
        model.addAttribute("newsList", content.list());
        return "admin/news/rows :: rows";
    }

    private LocalDateTime parseDateTime(String s) {
        if (s == null || s.isBlank()) return LocalDateTime.now();
        try {
            // HTML datetime-local: yyyy-MM-ddTHH:mm
            return LocalDateTime.parse(s, DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"));
        } catch (Exception e) {
            return LocalDateTime.now();
        }
    }
}
