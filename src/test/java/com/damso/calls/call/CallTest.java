package com.damso.calls.call;

import com.damso.calls.common.InvalidCallStateException;
import com.damso.calls.user.User;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CallTest {

    @Test
    void ring으로_생성하면_RINGING_상태로_시작한다() {
        Call call = Call.ring("caller-1", "callee-1", null, null, "room-1", CallFixture.NOW);

        assertThat(call.getState()).isEqualTo(CallState.RINGING);
        assertThat(call.getCallerIdentity()).isEqualTo("caller-1");
        assertThat(call.getCalleeIdentity()).isEqualTo("callee-1");
        assertThat(call.getRoomName()).isEqualTo("room-1");
        assertThat(call.getCreatedAt()).isEqualTo(CallFixture.NOW);
        assertThat(call.getAnsweredAt()).isNull();
        assertThat(call.getEndedAt()).isNull();
    }

    @Test
    void ring은_발신자와_수신자_유저를_각자_필드에_연결한다() {
        User caller = new User("caller-1", "발신자");
        User callee = new User("callee-1", null);

        Call call = Call.ring("caller-1", "callee-1", caller, callee, "room-1", CallFixture.NOW);

        assertThat(call.getCallerUser()).isSameAs(caller);
        assertThat(call.getCalleeUser()).isSameAs(callee);
    }

    @Test
    void ring의_필수_인자가_null이면_예외가_발생한다() {
        assertThatThrownBy(() -> Call.ring(null, "callee-1", null, null, "room-1", CallFixture.NOW))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> Call.ring("caller-1", null, null, null, "room-1", CallFixture.NOW))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> Call.ring("caller-1", "callee-1", null, null, null, CallFixture.NOW))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> Call.ring("caller-1", "callee-1", null, null, "room-1", null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void answer는_RINGING에서_ANSWERED로_전이하고_answeredAt을_기록한다() {
        Call call = CallFixture.ringing();

        call.answer(CallFixture.NOW.plusSeconds(3));

        assertThat(call.getState()).isEqualTo(CallState.ANSWERED);
        assertThat(call.getAnsweredAt()).isEqualTo(CallFixture.NOW.plusSeconds(3));
    }

    @Test
    void 이미_ANSWERED인_콜에_answer하면_예외가_발생하고_상태는_그대로다() {
        Call call = CallFixture.answered();

        assertThatThrownBy(() -> call.answer(CallFixture.NOW.plusSeconds(5)))
                .isInstanceOf(InvalidCallStateException.class)
                .hasMessageContaining("ANSWERED");
        assertThat(call.getState()).isEqualTo(CallState.ANSWERED);
        assertThat(call.getAnsweredAt()).isEqualTo(CallFixture.NOW.plusSeconds(3));
    }

    @Test
    void answer의_now가_null이면_예외가_발생하고_상태는_그대로다() {
        Call call = CallFixture.ringing();

        assertThatThrownBy(() -> call.answer(null))
                .isInstanceOf(NullPointerException.class);
        assertThat(call.getState()).isEqualTo(CallState.RINGING);
        assertThat(call.getAnsweredAt()).isNull();
    }
}
