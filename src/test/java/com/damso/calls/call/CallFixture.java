package com.damso.calls.call;

import java.time.Instant;

public class CallFixture {

    public static final Instant NOW = Instant.parse("2026-07-23T12:00:00Z");

    public static Call ringing() {
        return Call.ring("caller-1", "callee-1", null, null, "room-1", NOW);
    }

    public static Call answered() {
        Call call = ringing();
        call.answer(NOW.plusSeconds(3));
        return call;
    }

    public static Call ended() {
        Call call = answered();
        call.end(NOW.plusSeconds(60));
        return call;
    }
}
