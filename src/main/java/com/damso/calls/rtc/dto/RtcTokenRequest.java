package com.damso.calls.rtc.dto;

import jakarta.validation.constraints.NotBlank;

public record RtcTokenRequest(
        @NotBlank(message = "identity is required") String identity,
        String name,
        @NotBlank(message = "roomName is required") String roomName,
        Boolean isScheduledCall // 선택 필드 — 원시 boolean이면 필드 생략 시 Jackson이 400을 만든다
) {
    public boolean scheduledCall() {
        return Boolean.TRUE.equals(isScheduledCall);
    }
}
