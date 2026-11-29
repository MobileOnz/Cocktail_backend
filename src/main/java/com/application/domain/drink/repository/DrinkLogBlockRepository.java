package com.application.domain.drink.repository;

import com.application.domain.drink.entity.DrinkLogBlock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface DrinkLogBlockRepository extends JpaRepository<DrinkLogBlock, Long> {

    boolean existsByBlockerMemberIdAndBlockedMemberId(Long blockerMemberId, Long blockedMemberId);

    @Query("SELECT b.blockedMemberId FROM DrinkLogBlock b WHERE b.blockerMemberId = :blocker")
    List<Long> findBlockedIds(@Param("blocker") Long blockerMemberId);
}
