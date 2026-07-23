package com.damso.calls.batch;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface DailyCallReportRepository extends JpaRepository<DailyCallReport, UUID> {

    List<DailyCallReport> findByReportDate(LocalDate reportDate);

    long deleteByReportDate(LocalDate reportDate);
}
