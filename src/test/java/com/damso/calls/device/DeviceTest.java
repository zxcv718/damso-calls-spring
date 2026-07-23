package com.damso.calls.device;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DeviceTest {

    @Test
    void 필수_인자가_null이면_예외가_발생한다() {
        assertThatThrownBy(() -> new Device(null, "apns-1", "voip-1", true, "prod"))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Device("callee-1", "apns-1", "voip-1", true, null))
                .isInstanceOf(NullPointerException.class);
    }
}
