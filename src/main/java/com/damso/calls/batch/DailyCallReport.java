package com.damso.calls.batch;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/** 일별 통화 결산 행 — 결산 배치의 산출물. (reportDate, calleeIdentity) 단위 멱등 */
@Entity
@Table(name = "daily_call_reports",
        uniqueConstraints = @UniqueConstraint(columnNames = {"report_date", "callee_identity"}))
public class DailyCallReport {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private LocalDate reportDate;

    @Column(nullable = false)
    private String calleeIdentity;

    @Column(nullable = false)
    private int totalCalls;

    @Column(nullable = false)
    private int completedCalls;

    @Column(nullable = false)
    private int missedCalls;

    @Column(nullable = false)
    private long totalDurationSeconds;

    @Column(nullable = false)
    private Instant createdAt;

    protected DailyCallReport() {
    }

    public DailyCallReport(LocalDate reportDate, String calleeIdentity, int totalCalls,
                           int completedCalls, int missedCalls, long totalDurationSeconds, Instant now) {
        this.reportDate = Objects.requireNonNull(reportDate, "reportDate");
        this.calleeIdentity = Objects.requireNonNull(calleeIdentity, "calleeIdentity");
        this.totalCalls = totalCalls;
        this.completedCalls = completedCalls;
        this.missedCalls = missedCalls;
        this.totalDurationSeconds = totalDurationSeconds;
        this.createdAt = Objects.requireNonNull(now, "now");
    }

    public UUID getId() {
        return id;
    }

    public LocalDate getReportDate() {
        return reportDate;
    }

    public String getCalleeIdentity() {
        return calleeIdentity;
    }

    public int getTotalCalls() {
        return totalCalls;
    }

    public int getCompletedCalls() {
        return completedCalls;
    }

    public int getMissedCalls() {
        return missedCalls;
    }

    public long getTotalDurationSeconds() {
        return totalDurationSeconds;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
