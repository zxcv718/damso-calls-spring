package com.damso.calls.call.dto;

import jakarta.validation.constraints.NotBlank;

public record InviteCallRequest(
        @NotBlank(message = "callerIdentity is required") String callerIdentity,
        String callerName,
        @NotBlank(message = "calleeIdentity is required") String calleeIdentity,
        String roomName
) {
}
