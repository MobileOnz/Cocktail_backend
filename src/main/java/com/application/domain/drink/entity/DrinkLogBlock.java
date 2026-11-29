package com.application.domain.drink.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** 잔 기록 작성자 차단. 차단한 회원에게는 그 작성자의 기록이 보이지 않는다. */
@Entity
@Table(name = "drink_log_block",
        uniqueConstraints = @UniqueConstraint(name = "uk_drink_log_block", columnNames = {"blocker_member_id", "blocked_member_id"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DrinkLogBlock {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "blocker_member_id", nullable = false)
    private Long blockerMemberId;

    @Column(name = "blocked_member_id", nullable = false)
    private Long blockedMemberId;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    public static DrinkLogBlock of(Long blockerMemberId, Long blockedMemberId) {
        DrinkLogBlock b = new DrinkLogBlock();
        b.blockerMemberId = blockerMemberId;
        b.blockedMemberId = blockedMemberId;
        b.createdAt = LocalDateTime.now();
        return b;
    }
}
