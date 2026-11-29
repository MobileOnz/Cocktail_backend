package com.application.domain.admin.controller;

import com.application.domain.admin.service.AdminBarService;
import com.application.domain.admin.service.AuditLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 관리자 바/메뉴 CRUD (T-19).
 * htmx: 목록/메뉴 테이블을 fragment 로 부분 갱신.
 * 모든 쓰기는 CSRF(admin 체인) + ROLE_ADMIN + 감사 로그(admin_audit_log).
 */
@Controller
@RequestMapping("/admin/bars")
@RequiredArgsConstructor
public class AdminBarController {

    private final AdminBarService bars;
    private final AuditLogService audit;

    // ─────────── 바 목록 / 폼 ───────────

    @GetMapping
    public String list(Model model) {
        model.addAttribute("bars", bars.listBars());
        return "admin/bar/list";
    }

    @GetMapping("/new")
    public String createForm(Model model) {
        model.addAttribute("bar", Map.of());
        model.addAttribute("hours", Map.of());
        model.addAttribute("mode", "create");
        addChoices(model, List.of(), List.of());
        return "admin/bar/form";
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable long id, Model model) {
        Map<String, Object> bar = bars.getBar(id);
        model.addAttribute("bar", bar);
        model.addAttribute("hours", jsonMap(bar.get("hours")));
        model.addAttribute("mode", "edit");
        addChoices(model, jsonList(bar.get("moods")), jsonList(bar.get("styles")));
        return "admin/bar/form";
    }

    private void addChoices(Model model, List<String> moods, List<String> styles) {
        model.addAttribute("moodChoices", bars.moodChoices());
        model.addAttribute("styleChoices", bars.styleChoices());
        model.addAttribute("selectedMoods", moods);
        model.addAttribute("selectedStyles", styles);
    }

    /** hours jsonb → {"mon":"19:00-02:00"}. 'closed' 는 폼에 '휴무'로 보인다. */
    @SuppressWarnings("unchecked")
    private static Map<String, String> jsonMap(Object v) {
        if (v == null) return Map.of();
        try {
            Map<String, String> m = new com.fasterxml.jackson.databind.ObjectMapper().readValue(v.toString(), Map.class);
            Map<String, String> out = new java.util.HashMap<>();
            m.forEach((k, val) -> out.put(k, "closed".equals(val) ? "휴무" : val));
            return out;
        } catch (Exception e) {
            return Map.of();
        }
    }

    /** jsonb 컬럼은 JDBC 로 PGobject/String 으로 온다. */
    private static List<String> jsonList(Object v) {
        if (v == null) return List.of();
        try {
            return List.of(new com.fasterxml.jackson.databind.ObjectMapper().readValue(v.toString(), String[].class));
        } catch (Exception e) {
            return List.of();
        }
    }

    @PostMapping
    public String create(@ModelAttribute AdminBarService.BarForm form, Model model,
                         jakarta.servlet.http.HttpServletRequest request,
                         jakarta.servlet.http.HttpServletResponse response) {
        try {
            long id = bars.createBar(form);
            audit.log("CREATE", "bar", id, null, Map.of("nameKo", form.nameKo()));
            // 새로 만든 뒤 같은 폼에서 또 누르면 하나 더 생긴다 → 목록으로 보낸다 (htmx 가 HX-Redirect 를 따른다)
            response.setHeader("HX-Redirect", request.getContextPath() + "/admin/bars");
            return ok(model, "'" + form.nameKo() + "' 바를 등록했어요");
        } catch (IllegalArgumentException e) {
            return err(model, e.getMessage());
        }
    }

    @PostMapping("/{id}")
    public String update(@PathVariable long id, @ModelAttribute AdminBarService.BarForm form, Model model) {
        try {
            Map<String, Object> before = bars.getBar(id);
            bars.updateBar(id, form);
            audit.log("UPDATE", "bar", id, Map.of("nameKo", String.valueOf(before.get("name_ko"))),
                    Map.of("nameKo", form.nameKo()));
            return ok(model, "저장했어요");
        } catch (IllegalArgumentException e) {
            return err(model, e.getMessage());
        }
    }

    private String ok(Model model, String msg) {
        model.addAttribute("msg", msg);
        model.addAttribute("href", "/admin/bars");
        return "admin/fragments/result :: ok";
    }

    private String err(Model model, String msg) {
        model.addAttribute("msg", msg);
        return "admin/fragments/result :: err";
    }

    // ─────────── 메뉴 (카테고리 / 아이템) ───────────

    @GetMapping("/{barId}/menu")
    public String menu(@PathVariable long barId, Model model) {
        model.addAttribute("bar", bars.getBar(barId));
        model.addAttribute("categories", bars.listCategories(barId));
        model.addAttribute("items", bars.listItems(barId));
        return "admin/bar/menu";
    }

    @PostMapping("/{barId}/menu/categories")
    public String addCategory(@PathVariable long barId,
                              @RequestParam String nameKo,
                              @RequestParam(required = false) String nameEn,
                              @RequestParam(defaultValue = "0") double priority,
                              Model model) {
        long id = bars.createCategory(barId, nameKo, nameEn, priority);
        audit.log("CREATE", "bar_menu_category", id, null, Map.of("barId", barId, "nameKo", nameKo));
        return menuItemsFragment(barId, model);
    }

    @PostMapping("/{barId}/menu/items")
    public String addItem(@PathVariable long barId,
                          @RequestParam(required = false) Long categoryId,
                          @RequestParam String name,
                          @RequestParam(required = false) String nameEn,
                          @RequestParam String price,
                          @RequestParam(required = false) String description,
                          @RequestParam(defaultValue = "true") boolean available,
                          Model model) {
        long id = bars.createItem(barId, categoryId, name, nameEn, price, description, available);
        audit.log("CREATE", "bar_menu_item", id, null, Map.of("barId", barId, "name", name, "price", price));
        return menuItemsFragment(barId, model);
    }

    @PostMapping("/{barId}/menu/items/{itemId}")
    public String updateItem(@PathVariable long barId,
                             @PathVariable long itemId,
                             @RequestParam String name,
                             @RequestParam(required = false) String nameEn,
                             @RequestParam String price,
                             @RequestParam(required = false) String description,
                             @RequestParam(defaultValue = "true") boolean available,
                             Model model) {
        bars.updateItem(itemId, name, nameEn, price, description, available);
        audit.log("UPDATE", "bar_menu_item", itemId, null, Map.of("name", name, "price", price));
        return menuItemsFragment(barId, model);
    }

    @DeleteMapping("/{barId}/menu/items/{itemId}")
    public String deleteItem(@PathVariable long barId, @PathVariable long itemId, Model model) {
        bars.deleteItem(itemId);
        audit.log("DELETE", "bar_menu_item", itemId, null, null);
        return menuItemsFragment(barId, model);
    }

    private String menuItemsFragment(long barId, Model model) {
        model.addAttribute("bar", bars.getBar(barId));
        model.addAttribute("categories", bars.listCategories(barId));
        model.addAttribute("items", bars.listItems(barId));
        return "admin/bar/menu :: itemsBlock";
    }
}
