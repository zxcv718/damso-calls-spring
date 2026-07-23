package com.damso.calls.call.dto;

import jakarta.validation.constraints.NotBlank;

public record CallIdRequest(@NotBlank(message = "callId is required") String callId) {
}
