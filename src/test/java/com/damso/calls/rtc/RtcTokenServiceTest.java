package com.damso.calls.rtc;

import com.damso.calls.call.CallRepository;
import com.damso.calls.call.CallState;
import com.damso.calls.common.CallAlreadyActiveException;
import com.damso.calls.common.ServerAtCapacityException;
import com.damso.calls.rtc.dto.RtcTokenResponse;
import com.damso.calls.user.User;
import com.damso.calls.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RtcTokenServiceTest {

    private CallRepository callRepository;
    private UserRepository userRepository;
    private RtcTokenService service;

    @BeforeEach
    void setUp() {
        callRepository = mock(CallRepository.class);
        userRepository = mock(UserRepository.class);
        service = new RtcTokenService(callRepository, userRepository, 2); // max=2로 낮춰 검증

        when(userRepository.upsert(anyString(), any()))
                .thenAnswer(inv -> new User(inv.getArgument(0), inv.getArgument(1)));
        when(callRepository.existsActiveAnsweredBy(any())).thenReturn(false);
        when(callRepository.countByStateNotAndEndedAtIsNull(CallState.ENDED)).thenReturn(0L);
    }

    @Test
    void 통과하면_토큰을_발급한다() {
        RtcTokenResponse response = service.issueToken("callee-1", null, "room-1", false);

        assertThat(response.token()).isNotBlank();
        assertThat(response.roomName()).isEqualTo("room-1");
    }

    @Test
    void 자기_room의_ringing은_예약_수락을_막지_않는다() { // 시나리오 3행
        // answered만 판정하므로 ringing 존재는 existsActiveAnsweredBy=false — 통과해야 한다
        RtcTokenResponse response = service.issueToken("callee-1", null, "scheduled-room", true);

        assertThat(response.token()).isNotBlank();
    }

    @Test
    void 이미_answered_통화_중이면_409_예외() { // 시나리오 4행
        when(callRepository.existsActiveAnsweredBy(any())).thenReturn(true);

        assertThatThrownBy(() -> service.issueToken("callee-1", null, "room-1", false))
                .isInstanceOf(CallAlreadyActiveException.class);
    }

    @Test
    void 활성_콜이_최대치면_503_예외() { // 시나리오 5행
        when(callRepository.countByStateNotAndEndedAtIsNull(CallState.ENDED)).thenReturn(2L);

        assertThatThrownBy(() -> service.issueToken("callee-1", null, "room-1", false))
                .isInstanceOf(ServerAtCapacityException.class);
    }

    @Test
    void 통화_중이면서_용량_초과면_409가_먼저다() { // 원본 검사 순서(409 → 503) 고정
        when(callRepository.existsActiveAnsweredBy(any())).thenReturn(true);
        when(callRepository.countByStateNotAndEndedAtIsNull(CallState.ENDED)).thenReturn(2L);

        assertThatThrownBy(() -> service.issueToken("callee-1", null, "room-1", false))
                .isInstanceOf(CallAlreadyActiveException.class);
    }
}
