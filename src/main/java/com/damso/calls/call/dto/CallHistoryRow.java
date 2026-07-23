package com.damso.calls.call.dto;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/** MyBatis 조회 전용 행 — duration 계산은 DB 방언 의존을 피해 Java에서 */
public record CallHistoryRow(
        UUID id,
        String callerIdentity,
        String calleeIdentity,
        String roomName,
        String state,
        Instant createdAt,
        Instant answeredAt,
        Instant endedAt
) {
    /**
     * 부재중(answeredAt null)은 null — 0초 통화로 집계하지 않는다.
     * 주의: 진행 중(endedAt null)도 null이다 — 구분은 state로 하고, 시간 집계는 ENDED만 대상으로 할 것.
     * state는 DB 표기(대문자 'ENDED') — API 와이어 소문자와 다르니 원시 노출 금지.
     */
    public Long durationSeconds() {
        if (answeredAt == null || endedAt == null) {
            return null;
        }
        return Duration.between(answeredAt, endedAt).getSeconds();
    }
}
