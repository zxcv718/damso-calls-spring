package com.damso.calls.call.dto;

import com.damso.calls.call.Call;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;

/** 원본 toCallRow 대응 — answer/end 응답은 snake_case (원본의 표기 혼용 그대로 재현) */
public record CallResponse(
        String id,
        @JsonProperty("room_name") String roomName,
        @JsonProperty("caller_identity") String callerIdentity,
        @JsonProperty("callee_identity") String calleeIdentity,
        String state,
        @JsonProperty("created_at") Instant createdAt,
        @JsonProperty("answered_at") Instant answeredAt,
        @JsonProperty("ended_at") Instant endedAt
) {
    public static CallResponse from(Call call) {
        return new CallResponse(
                String.valueOf(call.getId()),
                call.getRoomName(),
                call.getCallerIdentity(),
                call.getCalleeIdentity(),
                call.getState().wireName(),
                call.getCreatedAt(),
                call.getAnsweredAt(),
                call.getEndedAt());
    }
}
