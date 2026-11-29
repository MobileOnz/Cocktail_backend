package com.application.domain.drink.repository;

import com.application.domain.drink.entity.DrinkLogReport;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DrinkLogReportRepository extends JpaRepository<DrinkLogReport, Long> {

    boolean existsByDrinkLogIdAndReporterMemberId(Long drinkLogId, Long reporterMemberId);
}
