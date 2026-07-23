package com.damso.calls.call.dto;

import java.util.List;

/** 원본 InviteCallResult 대응 — camelCase (원본이 invite만 camelCase) */
public record InviteCallResponse(String callId, String roomName, String state, boolean deduped, Push push) {

    public record Push(int sent, int failed, List<String> invalidTokens, Stat voip, Stat alert) {
    }

    public record Stat(int sent, int failed) {
    }
}
