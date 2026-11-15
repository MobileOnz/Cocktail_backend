package com.application.domain.admin.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AdminBarHoursTest {

    private static AdminBarService.BarForm form(String mon, String tue, String wed) {
        return new AdminBarService.BarForm(null, "바", null, null, "주소", 37.5, 127.0, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null, null, null,
                mon, tue, wed, null, null, null, null);
    }

    @Test
    void 비개발자가_쓰는_여러_형식을_같은_모양으로() {
        assertThat(AdminBarService.hoursJson(form("19:00-02:00", "휴무", "19시-2시")))
                .isEqualTo("{\"mon\":\"19:00-02:00\",\"tue\":\"closed\",\"wed\":\"19:00-02:00\"}");
        assertThat(AdminBarService.hoursJson(form("19시30분~2시", null, null))).isEqualTo("{\"mon\":\"19:30-02:00\"}");
    }

    @Test
    void 모두_비우면_null_틀리면_안내() {
        assertThat(AdminBarService.hoursJson(form(null, " ", null))).isNull();
        assertThatThrownBy(() -> AdminBarService.hoursJson(form("저녁부터", null, null)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
