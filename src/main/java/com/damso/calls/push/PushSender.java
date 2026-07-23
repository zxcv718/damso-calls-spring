package com.damso.calls.push;

/**
 * APNs 절단면 (원본은 실물 APNs — README 명기).
 * 계약: 예외를 던지지 않고 실패를 PushResult로 보고한다 — invite 트랜잭션이 푸시 실패로 롤백되지 않게.
 */
public interface PushSender {

    PushResult send(PushRequest request);
}
