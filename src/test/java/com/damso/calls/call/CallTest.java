package com.damso.calls.call;

import com.damso.calls.user.User;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CallTest {

    private static final Instant NOW = Instant.parse("2026-07-23T12:00:00Z");

    @Test
    void ring으로_생성하면_RINGING_상태로_시작한다() {
        Call call = Call.ring("caller-1", "callee-1", null, null, "room-1", NOW);

        assertThat(call.getState()).isEqualTo(CallState.RINGING);
        assertThat(call.getCallerIdentity()).isEqualTo("caller-1");
        assertThat(call.getCalleeIdentity()).isEqualTo("callee-1");
        assertThat(call.getRoomName()).isEqualTo("room-1");
        assertThat(call.getCreatedAt()).isEqualTo(NOW);
        assertThat(call.getAnsweredAt()).isNull();
        assertThat(call.getEndedAt()).isNull();
    }

    @Test
    void ring은_발신자와_수신자_유저를_각자_필드에_연결한다() {
        User caller = new User("caller-1", "발신자");
        User callee = new User("callee-1", null);

        Call call = Call.ring("caller-1", "callee-1", caller, callee, "room-1", NOW);

        assertThat(call.getCallerUser()).isSameAs(caller);
        assertThat(call.getCalleeUser()).isSameAs(callee);
    }

    @Test
    void ring의_필수_인자가_null이면_예외가_발생한다() {
        assertThatThrownBy(() -> Call.ring(null, "callee-1", null, null, "room-1", NOW))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> Call.ring("caller-1", null, null, null, "room-1", NOW))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> Call.ring("caller-1", "callee-1", null, null, null, NOW))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> Call.ring("caller-1", "callee-1", null, null, "room-1", null))
                .isInstanceOf(NullPointerException.class);
    }
}
