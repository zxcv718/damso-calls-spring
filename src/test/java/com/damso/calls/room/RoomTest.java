package com.damso.calls.room;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RoomTest {

    private static final Instant NOW = Instant.parse("2026-07-23T12:00:00Z");

    @Test
    void 필수_인자가_null이면_예외가_발생한다() {
        assertThatThrownBy(() -> new Room(null, NOW))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Room("room-1", null))
                .isInstanceOf(NullPointerException.class);
    }
}
