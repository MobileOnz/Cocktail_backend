package com.application.domain.admin.controller;

import com.application.domain.admin.service.AdminDrinkService;
import com.application.domain.admin.service.AuditLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@Controller
@RequestMapping("/admin/drinks")
@RequiredArgsConstructor
public class AdminDrinkController {

    private final AdminDrinkService drinks;
    private final AuditLogService audit;

    @GetMapping
    public String list(@RequestParam(defaultValue = "all") String filter, Model model) {
        model.addAttribute("filter", filter);
        model.addAttribute("counts", drinks.counts());
        model.addAttribute("drinks", drinks.list(filter));
        return "admin/drink/list";
    }

    @PostMapping("/{id}/hide")
    public String hide(@PathVariable long id, @RequestParam(defaultValue = "all") String filter, Model model) {
        drinks.setStatus(id, "HIDDEN");
        audit.log("HIDE", "drink_log", id, null, null);
        return rows(filter, model);
    }

    @PostMapping("/{id}/show")
    public String show(@PathVariable long id, @RequestParam(defaultValue = "all") String filter, Model model) {
        drinks.setStatus(id, "VISIBLE");
        audit.log("SHOW", "drink_log", id, null, null);
        return rows(filter, model);
    }

    @DeleteMapping("/{id}")
    public String delete(@PathVariable long id, @RequestParam(defaultValue = "all") String filter, Model model) {
        drinks.delete(id);
        audit.log("DELETE", "drink_log", id, null, Map.of());
        return rows(filter, model);
    }

    private String rows(String filter, Model model) {
        model.addAttribute("filter", filter);
        model.addAttribute("drinks", drinks.list(filter));
        return "admin/drink/list :: rows";
    }
}
