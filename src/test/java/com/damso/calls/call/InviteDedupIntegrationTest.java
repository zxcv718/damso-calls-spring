package com.damso.calls.call;

import com.damso.calls.call.dto.InviteCallResponse;
import com.damso.calls.device.DeviceRepository;
import com.damso.calls.room.RoomRepository;
import com.damso.calls.user.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 시나리오 1행(스케줄러 재시도 + 관제 수동 발신 겹침)의 통합 검증.
 * "겹침"은 실전에서 ms~s 간격의 창 내 재발신이다 — 마이크로초 단위 완전 동시 요청은
 * 락 없는 시간창 설계(원본 동일)가 보장하지 않는 알려진 레이스로, README에 문서화한다.
 */
@SpringBootTest
class InviteDedupIntegrationTest {

    @Autowired
    CallService callService;

    @Autowired
    CallRepository callRepository;

    @Autowired
    UserRepository userRepository;

    @Autowired
    RoomRepository roomRepository;

    @Autowired
    DeviceRepository deviceRepository;

    @AfterEach
    void tearDown() {
        callRepository.deleteAll();
        deviceRepository.deleteAll();
        userRepository.deleteAll();
        roomRepository.deleteAll();
    }

    @Test
    void 창_내_재발신은_발신자가_달라도_같은_콜로_수렴한다() {
        InviteCallResponse first = callService.invite("caller-1", null, "callee-1", "overlap-room");
        InviteCallResponse second = callService.invite("caller-2", null, "callee-1", "overlap-room");

        assertThat(first.deduped()).isFalse();
        assertThat(second.deduped()).isTrue();
        assertThat(second.callId()).isEqualTo(first.callId());
        assertThat(callRepository.count()).isEqualTo(1);
    }
}
