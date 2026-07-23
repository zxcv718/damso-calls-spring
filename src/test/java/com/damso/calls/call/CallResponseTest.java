package com.damso.calls.call;

import com.damso.calls.call.dto.CallResponse;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CallResponseTest {

    @Test
    void ended_콜의_필드_8개를_전부_매핑한다() {
        // Instant 3개(created/answered/ended)는 위치 교환이 컴파일되는 레코드 슬롯 — 서로 다른 값으로 고정
        Call call = CallFixture.ended();

        CallResponse response = CallResponse.from(call);

        assertThat(response.id()).isEqualTo(String.valueOf(call.getId()));
        assertThat(response.roomName()).isEqualTo("room-1");
        assertThat(response.callerIdentity()).isEqualTo("caller-1");
        assertThat(response.calleeIdentity()).isEqualTo("callee-1");
        assertThat(response.state()).isEqualTo("ended");
        assertThat(response.createdAt()).isEqualTo(CallFixture.NOW);
        assertThat(response.answeredAt()).isEqualTo(CallFixture.NOW.plusSeconds(3));
        assertThat(response.endedAt()).isEqualTo(CallFixture.NOW.plusSeconds(60));
    }
}
