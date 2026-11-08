package com.application.domain.drink.repository;

import com.application.domain.drink.entity.DrinkLog;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface DrinkLogRepository extends JpaRepository<DrinkLog, Long> {

    /** 내 기록. id DESC 커서 페이징 — cursor 가 null 이면 첫 페이지. 숨김 처리된 것도 본인에게는 보인다. */
    @Query("""
            SELECT d FROM DrinkLog d
            WHERE d.memberId = :memberId AND (:cursor IS NULL OR d.id < :cursor)
            ORDER BY d.id DESC
            """)
    List<DrinkLog> findMine(@Param("memberId") Long memberId, @Param("cursor") Long cursor, Pageable pageable);

    long countByMemberId(Long memberId);

    long countByMemberIdAndCreatedAtAfter(Long memberId, java.time.LocalDateTime after);

    List<DrinkLog> findByBarIdAndStatusOrderByCreatedAtDesc(Long barId, String status, Pageable pageable);

    /** 차단한 작성자를 뺀 바 기록. blocked 는 비어 있으면 안 된다(NOT IN () 은 SQL 오류). */
    List<DrinkLog> findByBarIdAndStatusAndMemberIdNotInOrderByCreatedAtDesc(
            Long barId, String status, java.util.Collection<Long> blocked, Pageable pageable);

    long countByBarIdAndStatus(Long barId, String status);
}
