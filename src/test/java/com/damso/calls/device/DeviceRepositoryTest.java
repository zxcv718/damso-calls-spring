package com.damso.calls.device;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class DeviceRepositoryTest {

    @Autowired
    DeviceRepository deviceRepository;

    @Test
    void 토큰이_하나라도_있는_디바이스만_조회된다() {
        deviceRepository.save(new Device("callee-1", "apns-1", null, false, "prod"));
        deviceRepository.save(new Device("callee-1", null, "voip-1", true, "prod"));
        deviceRepository.save(new Device("callee-1", null, null, false, "prod"));
        deviceRepository.save(new Device("other", "apns-2", null, false, "prod"));

        List<Device> result = deviceRepository.findPushableByUserIdentity("callee-1");

        assertThat(result)
                .extracting(Device::getApnsToken, Device::getVoipToken)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple("apns-1", null),
                        org.assertj.core.groups.Tuple.tuple(null, "voip-1"));
    }
}
