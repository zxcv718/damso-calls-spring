package com.damso.calls.call.dto;

/** 결산 배치 reader가 소비하는 수신자별 일 집계 행 — ENDED만 대상 (부재중 duration은 0으로 합산) */
public record DailyCallAggregateRow(
        String calleeIdentity,
        int totalCalls,
        int completedCalls,
        int missedCalls,
        long totalDurationSeconds
) {
}
