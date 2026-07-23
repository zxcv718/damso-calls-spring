package com.damso.calls.device;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DeviceTest {

    private static final Instant NOW = Instant.parse("2026-07-23T12:00:00Z");

    @Test
    void 필수_인자가_null이면_예외가_발생한다() {
        assertThatThrownBy(() -> new Device(null, "apns-1", "voip-1", true, "prod"))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Device("callee-1", "apns-1", "voip-1", true, null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void invalidateApnsToken은_토큰을_지우고_invalidatedAt을_기록한다() {
        Device device = new Device("callee-1", "apns-1", "voip-1", true, "prod");

        device.invalidateApnsToken(NOW);

        assertThat(device.getApnsToken()).isNull();
        assertThat(device.getVoipToken()).isEqualTo("voip-1");
        assertThat(device.getInvalidatedAt()).isEqualTo(NOW);
    }

    @Test
    void invalidate의_now가_null이면_예외가_발생하고_토큰은_그대로다() {
        Device device = new Device("callee-1", "apns-1", "voip-1", true, "prod");

        assertThatThrownBy(() -> device.invalidateApnsToken(null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> device.invalidateVoipToken(null))
                .isInstanceOf(NullPointerException.class);
        assertThat(device.getApnsToken()).isEqualTo("apns-1");
        assertThat(device.getVoipToken()).isEqualTo("voip-1");
    }

    @Test
    void invalidateVoipToken은_voip_토큰만_지운다() {
        Device device = new Device("callee-1", "apns-1", "voip-1", true, "prod");

        device.invalidateVoipToken(NOW);

        assertThat(device.getVoipToken()).isNull();
        assertThat(device.getApnsToken()).isEqualTo("apns-1");
        assertThat(device.getInvalidatedAt()).isEqualTo(NOW);
    }
}
