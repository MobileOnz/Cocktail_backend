package com.application.domain.drink.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "drink_log_report",
        uniqueConstraints = @UniqueConstraint(name = "uk_drink_log_report", columnNames = {"drink_log_id", "reporter_member_id"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DrinkLogReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "drink_log_id", nullable = false)
    private Long drinkLogId;

    @Column(name = "reporter_member_id", nullable = false)
    private Long reporterMemberId;

    @Column(name = "reason", length = 200)
    private String reason;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    public static DrinkLogReport of(Long drinkLogId, Long reporterMemberId, String reason) {
        DrinkLogReport r = new DrinkLogReport();
        r.drinkLogId = drinkLogId;
        r.reporterMemberId = reporterMemberId;
        r.reason = reason;
        r.createdAt = LocalDateTime.now();
        return r;
    }
}
