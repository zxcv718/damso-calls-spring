package com.damso.calls.analysis;

import java.util.UUID;

/**
 * 통화 분석 절단면 (원본은 LLM 분석 — README 명기).
 * 계약: 이미 분석(요약 존재)된 콜의 skip은 구현체 책임이다.
 * 호출자는 fire-and-forget으로 부르며, 이 호출의 실패가 통화 종료를 실패시키지 않는다.
 * 주의: 호출은 end()의 커밋 전 트랜잭션 안에서 발화하므로, 비동기 구현체가 콜을 재조회하면
 * 커밋 전 상태(ANSWERED)를 볼 수 있다 — 구현체는 이를 감내(재시도 또는 지연 조회)해야 하며,
 * 비동기 본문의 예외는 호출자에게 전파되지 않으니 내부에서 처리해야 한다.
 */
public interface CallAnalyzer {

    void analyze(UUID callId);
}
