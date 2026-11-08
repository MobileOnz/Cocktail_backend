package com.application.domain.drink.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** 마신 잔 기록 (V28). bar_id 가 null 이면 집에서 만든/마신 잔. */
@Entity
@Table(name = "drink_log")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DrinkLog {

    public static final String VISIBLE = "VISIBLE";
    public static final String HIDDEN = "HIDDEN";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(name = "bar_id")
    private Long barId;

    @Column(name = "cocktail_id")
    private Long cocktailId;

    @Column(name = "custom_name", length = 80)
    private String customName;

    @Column(name = "rating")
    private Short rating;

    @Column(name = "photo_url", length = 500)
    private String photoUrl;

    @Column(name = "memo", length = 200)
    private String memo;

    @Column(name = "verified", nullable = false)
    private boolean verified;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "report_count", nullable = false)
    private int reportCount;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    public static DrinkLog create(Long memberId, Long barId, Long cocktailId, String customName,
                                  Integer rating, String photoUrl, String memo, boolean verified) {
        DrinkLog d = new DrinkLog();
        d.memberId = memberId;
        d.barId = barId;
        d.cocktailId = cocktailId;
        d.customName = customName;
        d.rating = rating == null ? null : rating.shortValue();
        d.photoUrl = photoUrl;
        d.memo = memo;
        d.verified = verified;
        d.status = VISIBLE;
        d.reportCount = 0;
        d.createdAt = LocalDateTime.now();
        return d;
    }

    public void addReport() {
        this.reportCount++;
    }

    public void hide() {
        this.status = HIDDEN;
    }

    public void show() {
        this.status = VISIBLE;
    }

    public boolean isVisible() {
        return VISIBLE.equals(status);
    }
}
