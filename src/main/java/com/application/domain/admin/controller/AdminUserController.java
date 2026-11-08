package com.application.domain.admin.controller;

import com.application.domain.admin.service.AdminAccountService;
import com.application.domain.admin.service.AdminBarService;
import com.application.domain.admin.service.AuditLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** 계정 관리 (ROLE_SUPER). */
@Controller
@RequestMapping("/admin/users")
@RequiredArgsConstructor
public class AdminUserController {

    private final AdminAccountService accounts;
    private final AdminBarService bars;
    private final AuditLogService audit;

    @GetMapping
    public String list(Model model) {
        model.addAttribute("users", accounts.list());
        model.addAttribute("barOptions", bars.listBars());
        return "admin/user/list";
    }

    @PostMapping
    public String create(@RequestParam String username, @RequestParam String role,
                         @RequestParam(required = false) Long barId, Model model) {
        try {
            String password = accounts.create(username, role, barId);
            audit.log("CREATE", "admin_user", null, null, Map.of("username", username, "role", role));
            return issued(model, username, password);
        } catch (IllegalArgumentException e) {
            return error(model, e.getMessage());
        }
    }

    @PostMapping("/{id}/reset")
    public String reset(@PathVariable long id, @RequestParam String username, Model model) {
        try {
            String password = accounts.resetPassword(id);
            audit.log("RESET_PASSWORD", "admin_user", id, null, Map.of("username", username));
            return issued(model, username, password);
        } catch (IllegalArgumentException e) {
            return error(model, e.getMessage());
        }
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable long id, Model model) {
        try {
            accounts.delete(id);
            audit.log("DELETE", "admin_user", id, null, null);
            model.addAttribute("msg", "계정을 지웠어요. 새로고침하면 목록에서 사라져요");
            model.addAttribute("href", "/admin/users");
            return "admin/fragments/result :: ok";
        } catch (IllegalArgumentException e) {
            return error(model, e.getMessage());
        }
    }

    private String issued(Model model, String username, String password) {
        model.addAttribute("username", username);
        model.addAttribute("password", password);
        return "admin/user/list :: issued";
    }

    private String error(Model model, String msg) {
        model.addAttribute("msg", msg);
        return "admin/fragments/result :: err";
    }
}
