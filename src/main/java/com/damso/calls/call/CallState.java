package com.damso.calls.call;

public enum CallState {
    RINGING, ANSWERED, ENDED;

    /** 원본 API의 소문자 표기 ('ringing' 등) — DTO 조립 시에만 사용 */
    public String wireName() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
