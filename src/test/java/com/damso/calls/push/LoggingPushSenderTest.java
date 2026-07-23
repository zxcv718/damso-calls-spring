package com.damso.calls.push;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class LoggingPushSenderTest {

    private final LoggingPushSender sender = new LoggingPushSender();

    @Test
    void 모든_토큰을_전송_성공으로_보고한다() {
        PushRequest request = PushRequest.voip(
                List.of(new PushToken("t1", "prod"), new PushToken("t2", "sandbox")),
                Map.of("callId", "c-1"));

        PushResult result = sender.send(request);

        assertThat(result.sent()).isEqualTo(2);
        assertThat(result.failed()).isZero();
        assertThat(result.invalidTokens()).isEmpty();
    }
}
