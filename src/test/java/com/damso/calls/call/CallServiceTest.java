package com.damso.calls.call;

import com.damso.calls.analysis.CallAnalyzer;
import com.damso.calls.call.dto.InviteCallResponse;
import com.damso.calls.common.CallNotFoundException;
import com.damso.calls.device.Device;
import com.damso.calls.device.DeviceRepository;
import com.damso.calls.push.PushRequest;
import com.damso.calls.push.PushResult;
import com.damso.calls.push.PushSender;
import com.damso.calls.push.PushType;
import com.damso.calls.room.RoomRepository;
import com.damso.calls.user.User;
import com.damso.calls.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CallServiceTest {

    private CallRepository callRepository;
    private UserRepository userRepository;
    private RoomRepository roomRepository;
    private DeviceRepository deviceRepository;
    private PushSender pushSender;
    private CallAnalyzer callAnalyzer;
    private CallService callService;

    @BeforeEach
    void setUp() {
        callRepository = mock(CallRepository.class);
        userRepository = mock(UserRepository.class);
        roomRepository = mock(RoomRepository.class);
        deviceRepository = mock(DeviceRepository.class);
        pushSender = mock(PushSender.class);
        callAnalyzer = mock(CallAnalyzer.class);
        Clock fixed = Clock.fixed(CallFixture.NOW, ZoneOffset.UTC);
        callService = new CallService(callRepository, userRepository, roomRepository,
                deviceRepository, pushSender, callAnalyzer, fixed);

        when(userRepository.upsert(anyString(), any()))
                .thenAnswer(inv -> new User(inv.getArgument(0), inv.getArgument(1)));
        when(callRepository.save(any(Call.class))).thenAnswer(inv -> inv.getArgument(0));
        when(callRepository.findFirstByCalleeIdentityAndRoomNameAndStateAndCreatedAtAfter(
                anyString(), anyString(), any(), any())).thenReturn(Optional.empty());
        when(deviceRepository.findPushableByUserIdentity(anyString())).thenReturn(List.of());
        when(pushSender.send(any())).thenReturn(PushResult.empty());
    }

    @Test
    void 창_내_ringing이_있으면_콜을_재사용하고_푸시만_재전송한다() { // 시나리오 1·6행
        Call existing = CallFixture.ringing();
        when(callRepository.findFirstByCalleeIdentityAndRoomNameAndStateAndCreatedAtAfter(
                "callee-1", "room-1", CallState.RINGING, CallFixture.NOW.minusSeconds(30)))
                .thenReturn(Optional.of(existing));
        when(deviceRepository.findPushableByUserIdentity("callee-1"))
                .thenReturn(List.of(new Device("callee-1", null, "voip-1", true, "prod")));
        when(pushSender.send(any())).thenReturn(new PushResult(1, 0, List.of()));

        InviteCallResponse response = callService.invite("caller-1", null, "callee-1", "room-1");

        assertThat(response.deduped()).isTrue();
        assertThat(response.state()).isEqualTo("ringing");
        verify(callRepository, never()).save(any());
        verify(userRepository, never()).upsert(anyString(), any());
        verify(pushSender).send(any()); // 유실 복구 — 같은 콜로 재푸시
    }

    @Test
    void 창_밖이면_유저_upsert_후_새_콜을_만든다() {
        InviteCallResponse response = callService.invite("caller-1", "발신자", "callee-1", "room-1");

        assertThat(response.deduped()).isFalse();
        assertThat(response.state()).isEqualTo("ringing");
        verify(userRepository).upsert("caller-1", "발신자");
        verify(userRepository).upsert("callee-1", null);
        verify(callRepository).save(any(Call.class));
        verify(roomRepository).createIfMissing("room-1", CallFixture.NOW);
    }

    @Test
    void roomName이_없거나_공백뿐이면_call_접두사_room을_생성한다() {
        assertThat(callService.invite("caller-1", null, "callee-1", null).roomName())
                .startsWith("call-");
        assertThat(callService.invite("caller-1", null, "callee-1", "  ").roomName())
                .startsWith("call-");
    }

    @Test
    void roomName은_trim되어_게이트_키와_응답에_쓰인다() {
        InviteCallResponse response = callService.invite("caller-1", null, "callee-1", " room-1 ");

        assertThat(response.roomName()).isEqualTo("room-1");
        verify(callRepository).findFirstByCalleeIdentityAndRoomNameAndStateAndCreatedAtAfter(
                "callee-1", "room-1", CallState.RINGING, CallFixture.NOW.minusSeconds(30));
    }

    @Test
    void 수신_중인_유저도_발신은_차단되지_않는다() { // 시나리오 2행 — 역방향 무교착
        // callee-1이 room-1에서 수신 중(ringing)이어도, callee-1이 caller가 되어 다른 room으로 발신하면 새 콜
        InviteCallResponse response = callService.invite("callee-1", null, "other-callee", "room-2");

        assertThat(response.deduped()).isFalse();
        verify(callRepository).save(any(Call.class));
        // 게이트 키가 정확히 (수신자, room)인지 고정 — caller 기준으로 잘못 걸면 이 verify가 잡는다
        verify(callRepository).findFirstByCalleeIdentityAndRoomNameAndStateAndCreatedAtAfter(
                "other-callee", "room-2", CallState.RINGING, CallFixture.NOW.minusSeconds(30));
    }

    @Test
    void callkit_지원_voip_토큰은_voip로_나머지는_alert로_분기한다() {
        when(deviceRepository.findPushableByUserIdentity("callee-1")).thenReturn(List.of(
                new Device("callee-1", "apns-a", "voip-a", true, "prod"),
                new Device("callee-1", "apns-b", null, true, "prod"),
                new Device("callee-1", "apns-c", "voip-c", false, "prod")));
        when(pushSender.send(any())).thenReturn(new PushResult(1, 0, List.of()))
                .thenReturn(new PushResult(2, 0, List.of()));

        InviteCallResponse response = callService.invite("caller-1", "발신자", "callee-1", "room-1");

        ArgumentCaptor<PushRequest> captor = ArgumentCaptor.forClass(PushRequest.class);
        verify(pushSender, times(2)).send(captor.capture());
        PushRequest voip = captor.getAllValues().get(0);
        PushRequest alert = captor.getAllValues().get(1);
        assertThat(voip.type()).isEqualTo(PushType.VOIP);
        assertThat(voip.tokens()).hasSize(1);
        assertThat(alert.type()).isEqualTo(PushType.ALERT);
        assertThat(alert.tokens()).hasSize(2);
        assertThat(alert.title()).isEqualTo("수신 전화");
        assertThat(alert.body()).isEqualTo("발신자님이 전화 중");
        assertThat(alert.category()).isEqualTo("INCOMING_CALL");
        assertThat(alert.sound()).isEqualTo("ringtone.caf");
        assertThat(alert.interruptionLevel()).isEqualTo("time-sensitive");
        assertThat(voip.payload())
                .containsEntry("roomName", "room-1")
                .containsEntry("callerName", "발신자")
                .containsEntry("callerIdentity", "caller-1")
                .containsKey("callId");
        assertThat(response.push().sent()).isEqualTo(3);
        assertThat(response.push().voip().sent()).isEqualTo(1);
        assertThat(response.push().alert().sent()).isEqualTo(2);
    }

    @Test
    void callerName이_없으면_identity가_표시명으로_쓰인다() {
        when(deviceRepository.findPushableByUserIdentity("callee-1"))
                .thenReturn(List.of(new Device("callee-1", "apns-1", null, false, "prod")));
        when(pushSender.send(any())).thenReturn(new PushResult(1, 0, List.of()));

        callService.invite("caller-1", null, "callee-1", "room-1");

        ArgumentCaptor<PushRequest> captor = ArgumentCaptor.forClass(PushRequest.class);
        verify(pushSender).send(captor.capture());
        assertThat(captor.getValue().body()).isEqualTo("caller-1님이 전화 중");
        assertThat(captor.getValue().payload()).containsEntry("callerName", "caller-1");
    }

    @Test
    void 토큰이_없으면_푸시를_보내지_않는다() {
        InviteCallResponse response = callService.invite("caller-1", null, "callee-1", "room-1");

        verify(pushSender, never()).send(any());
        assertThat(response.push().sent()).isZero();
    }

    @Test
    void 무효_토큰은_디바이스에서_invalidate된다() {
        Device voipDevice = new Device("callee-1", null, "voip-bad", true, "prod");
        when(deviceRepository.findPushableByUserIdentity("callee-1")).thenReturn(List.of(voipDevice));
        when(pushSender.send(any())).thenReturn(new PushResult(0, 1, List.of("voip-bad")));
        when(deviceRepository.findByVoipToken("voip-bad")).thenReturn(List.of(voipDevice));

        InviteCallResponse response = callService.invite("caller-1", null, "callee-1", "room-1");

        assertThat(voipDevice.getVoipToken()).isNull();
        assertThat(voipDevice.getInvalidatedAt()).isEqualTo(CallFixture.NOW);
        assertThat(response.push().invalidTokens()).containsExactly("voip-bad");
    }

    @Test
    void 무효_apns_토큰도_디바이스에서_invalidate된다() {
        // voip쪽과 대칭 — 두 블록이 공유 헬퍼가 아닌 중복 코드라 복사 실수를 각자 잡아야 한다
        Device alertDevice = new Device("callee-1", "apns-bad", null, false, "prod");
        when(deviceRepository.findPushableByUserIdentity("callee-1")).thenReturn(List.of(alertDevice));
        when(pushSender.send(any())).thenReturn(new PushResult(0, 1, List.of("apns-bad")));
        when(deviceRepository.findByApnsToken("apns-bad")).thenReturn(List.of(alertDevice));

        InviteCallResponse response = callService.invite("caller-1", null, "callee-1", "room-1");

        assertThat(alertDevice.getApnsToken()).isNull();
        assertThat(alertDevice.getInvalidatedAt()).isEqualTo(CallFixture.NOW);
        assertThat(response.push().invalidTokens()).containsExactly("apns-bad");
    }

    @Test
    void PushSender가_계약을_어기고_예외를_던져도_invite는_성공한다() {
        when(deviceRepository.findPushableByUserIdentity("callee-1"))
                .thenReturn(List.of(new Device("callee-1", null, "voip-1", true, "prod")));
        when(pushSender.send(any())).thenThrow(new RuntimeException("adapter bug"));

        InviteCallResponse response = callService.invite("caller-1", null, "callee-1", "room-1");

        assertThat(response.deduped()).isFalse();
        assertThat(response.push().sent()).isZero();
        verify(callRepository).save(any(Call.class)); // 콜 생성은 롤백되지 않는다
    }

    @Test
    void answer는_콜을_찾아_전이시키고_snake_case_응답을_만든다() {
        Call call = CallFixture.ringing();
        UUID id = UUID.randomUUID();
        when(callRepository.findById(id)).thenReturn(Optional.of(call));

        var response = callService.answer(id);

        assertThat(call.getState()).isEqualTo(CallState.ANSWERED);
        assertThat(response.state()).isEqualTo("answered");
        assertThat(response.answeredAt()).isEqualTo(CallFixture.NOW);
    }

    @Test
    void 없는_콜에_answer하면_CallNotFoundException() {
        UUID id = UUID.randomUUID();
        when(callRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> callService.answer(id))
                .isInstanceOf(CallNotFoundException.class);
    }

    @Test
    void end는_전이_후_분석을_트리거한다() {
        Call call = CallFixture.answered();
        UUID id = UUID.randomUUID();
        when(callRepository.findById(id)).thenReturn(Optional.of(call));

        var response = callService.end(id);

        assertThat(call.getState()).isEqualTo(CallState.ENDED);
        assertThat(response.state()).isEqualTo("ended");
        verify(callAnalyzer).analyze(id);
    }

    @Test
    void 분석_트리거가_실패해도_end는_성공한다() {
        Call call = CallFixture.answered();
        UUID id = UUID.randomUUID();
        when(callRepository.findById(id)).thenReturn(Optional.of(call));
        doThrow(new RuntimeException("analyzer down")).when(callAnalyzer).analyze(id);

        var response = callService.end(id);

        assertThat(response.state()).isEqualTo("ended");
        assertThat(call.getState()).isEqualTo(CallState.ENDED);
    }
}
