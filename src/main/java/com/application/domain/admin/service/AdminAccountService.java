package com.application.domain.admin.service;

import com.application.domain.admin.entity.AdminUser;
import com.application.domain.admin.repository.AdminUserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.List;
import java.util.Map;

/**
 * 어드민 계정 관리 (최고 관리자 전용).
 * 동료(비개발자)에게 콘텐츠 계정(ADMIN)을, 바 사장님에게 파트너 계정(PARTNER + 바)을 만들어 준다.
 * 비밀번호는 서버가 만들어 한 번만 보여준다 — 받은 사람이 로그인 후 바꾸는 흐름은 아직 없으니 안전한 채널로 전달.
 */
@Service
@RequiredArgsConstructor
public class AdminAccountService {

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final AdminUserRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final JdbcTemplate jdbc;

    public List<Map<String, Object>> list() {
        return jdbc.queryForList(
                "SELECT u.id, u.username, u.role, u.created_at, b.name_ko AS bar_name " +
                "FROM admin_user u LEFT JOIN bar b ON b.id = u.bar_id ORDER BY u.role, u.username");
    }

    /** @return 만든 임시 비밀번호 (화면에 한 번만 보여준다) */
    @Transactional
    public String create(String username, String role, Long barId) {
        String u = username == null ? "" : username.strip();
        if (!u.matches("[A-Za-z0-9._-]{3,60}")) {
            throw new IllegalArgumentException("아이디는 영문·숫자·._- 로 3자 이상이어야 해요");
        }
        if (!List.of("ADMIN", "PARTNER").contains(role)) {
            throw new IllegalArgumentException("권한을 골라 주세요");
        }
        if ("PARTNER".equals(role) && barId == null) {
            throw new IllegalArgumentException("사장님 계정은 관리할 바를 골라야 해요");
        }
        if (repository.findByUsername(u).isPresent()) {
            throw new IllegalArgumentException("이미 있는 아이디예요: " + u);
        }
        String password = randomPassword();
        repository.save(AdminUser.builder()
                .username(u)
                .passwordHash(passwordEncoder.encode(password))
                .role(role)
                .barId("PARTNER".equals(role) ? barId : null)
                .build());
        return password;
    }

    @Transactional
    public String resetPassword(long id) {
        AdminUser user = repository.findById(id).orElseThrow(() -> new IllegalArgumentException("계정이 없어요"));
        if ("SUPER".equals(user.getRole())) {
            throw new IllegalArgumentException("최고 관리자 비밀번호는 서버 환경변수로만 바꿔요");
        }
        String password = randomPassword();
        user.changePassword(passwordEncoder.encode(password));
        return password;
    }

    @Transactional
    public void delete(long id) {
        AdminUser user = repository.findById(id).orElseThrow(() -> new IllegalArgumentException("계정이 없어요"));
        if ("SUPER".equals(user.getRole())) {
            throw new IllegalArgumentException("최고 관리자 계정은 지울 수 없어요");
        }
        repository.delete(user);
    }

    private static String randomPassword() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 12; i++) sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        return sb.toString();
    }
}
