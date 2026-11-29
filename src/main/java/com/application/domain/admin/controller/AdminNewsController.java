package com.application.domain.admin.controller;

import com.application.domain.magazine.service.AdminStoryService;
import com.application.domain.admin.service.AuditLogService;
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
    private final com.application.domain.admin.service.AdminBarService bars;
    private final AuditLogService audit;

    @GetMapping
    public String list(Model model) {
        model.addAttribute("newsAvailable", true);
        model.addAttribute("newsList", content.list());
        return "admin/news/list";
    }

    @GetMapping("/new")
    public String createForm(@RequestParam(defaultValue = "STORY") String kind, Model model) {
        model.addAttribute("news", Map.of("kind", kind));
        model.addAttribute("mode", "create");
        addFormData(model);
        return "admin/news/form";
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable long id, Model model) {
        model.addAttribute("news", content.get(id));
        model.addAttribute("mode", "edit");
        addFormData(model);
        return "admin/news/form";
    }

    private void addFormData(Model model) {
        model.addAttribute("kinds", AdminStoryService.KINDS);
        model.addAttribute("subcategories", content.subcategorySuggestions());
        model.addAttribute("barOptions", bars.listBars());
    }

    @PostMapping
    public String create(@RequestParam String kind,
                         @RequestParam(required = false) String subcategory,
                         @RequestParam String title,
                         @RequestParam(required = false) String summary,
                         @RequestParam(required = false) String content_,
                         @RequestParam(required = false) String videoUrl,
                         @RequestParam(required = false) String source,
                         @RequestParam(required = false) String authorBio,
                         @RequestParam(required = false) String publishedAt,
                         @RequestParam(defaultValue = "false") boolean publish,
                         Model model,
                         jakarta.servlet.http.HttpServletRequest request,
                         jakarta.servlet.http.HttpServletResponse response) {
        try {
            LocalDateTime pub = parseDateTime(publishedAt);
            long id = content.createArticle(kind, subcategory, title, summary, content_, videoUrl, source, authorBio, pub, publish);
            audit.log("CREATE", "magazine", id, null,
                    Map.of("title", title, "kind", kind, "publish", publish, "publishedAt", String.valueOf(pub)));
            // 새로 만든 뒤 같은 폼에서 또 누르면 하나 더 생긴다 → 목록으로 보낸다 (htmx 가 HX-Redirect 를 따른다)
            response.setHeader("HX-Redirect", request.getContextPath() + "/admin/news");
            return result(model, true, publish ? "발행했어요" : "임시저장했어요 (앱에는 아직 안 보여요)");
        } catch (IllegalArgumentException e) {
            return result(model, false, e.getMessage());
        }
    }

    @PostMapping("/{id}")
    public String update(@PathVariable long id,
                         @RequestParam String kind,
                         @RequestParam(required = false) String subcategory,
                         @RequestParam String title,
                         @RequestParam(required = false) String summary,
                         @RequestParam(required = false) String content_,
                         @RequestParam(required = false) String videoUrl,
                         @RequestParam(required = false) String source,
                         @RequestParam(required = false) String authorBio,
                         @RequestParam(required = false) String publishedAt,
                         @RequestParam(defaultValue = "false") boolean publish,
                         Model model) {
        try {
            Map<String, Object> before = content.get(id);
            // 발행일시를 비워 두면 원래 발행일을 유지한다 (수정할 때마다 '방금 발행'으로 바뀌지 않게)
            boolean blank = publishedAt == null || publishedAt.isBlank();
            LocalDateTime pub = blank && before.get("published_at") instanceof LocalDateTime prev
                    ? prev : parseDateTime(publishedAt);
            content.updateArticle(id, kind, subcategory, title, summary, content_, videoUrl, source, authorBio, pub, publish);
            audit.log("UPDATE", "magazine", id, Map.of("title", String.valueOf(before.get("title"))),
                    Map.of("title", title, "kind", kind, "publish", publish));
            return result(model, true, publish ? "저장했어요 (발행 중)" : "저장했어요 (임시저장 — 앱에는 안 보여요)");
        } catch (IllegalArgumentException e) {
            return result(model, false, e.getMessage());
        }
    }

    @DeleteMapping("/{id}")
    public String delete(@PathVariable long id, Model model) {
        Map<String, Object> before = content.get(id);
        content.delete(id);
        audit.log("DELETE", "magazine", id, Map.of("title", String.valueOf(before.get("title"))), null);
        model.addAttribute("newsList", content.list());
        return "admin/news/rows :: rows";
    }

    private String result(Model model, boolean ok, String msg) {
        model.addAttribute("msg", msg);
        model.addAttribute("href", "/admin/news");
        return ok ? "admin/fragments/result :: ok" : "admin/fragments/result :: err";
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
