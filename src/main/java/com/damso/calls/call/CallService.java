package com.damso.calls.call;

import com.damso.calls.analysis.CallAnalyzer;
import com.damso.calls.call.dto.CallResponse;
import com.damso.calls.call.dto.InviteCallResponse;
import com.damso.calls.common.CallNotFoundException;
import com.damso.calls.device.Device;
import com.damso.calls.device.DeviceRepository;
import com.damso.calls.push.PushRequest;
import com.damso.calls.push.PushResult;
import com.damso.calls.push.PushSender;
import com.damso.calls.push.PushToken;
import com.damso.calls.room.RoomRepository;
import com.damso.calls.user.User;
import com.damso.calls.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class CallService {

    private static final int DEDUP_WINDOW_SECONDS = 30;

    private static final Logger log = LoggerFactory.getLogger(CallService.class);

    private final CallRepository callRepository;
    private final UserRepository userRepository;
    private final RoomRepository roomRepository;
    private final DeviceRepository deviceRepository;
    private final PushSender pushSender;
    private final CallAnalyzer callAnalyzer;
    private final Clock clock;

    public CallService(CallRepository callRepository, UserRepository userRepository,
                       RoomRepository roomRepository, DeviceRepository deviceRepository,
                       PushSender pushSender, CallAnalyzer callAnalyzer, Clock clock) {
        this.callRepository = callRepository;
        this.userRepository = userRepository;
        this.roomRepository = roomRepository;
        this.deviceRepository = deviceRepository;
        this.pushSender = pushSender;
        this.callAnalyzer = callAnalyzer;
        this.clock = clock;
    }

    @Transactional
    public InviteCallResponse invite(String callerIdentity, String callerName,
                                     String calleeIdentity, String roomName) {
        Instant now = clock.instant();
        String resolvedRoom = (roomName == null || roomName.isBlank())
                ? "call-" + UUID.randomUUID()
                : roomName.trim();
        roomRepository.createIfMissing(resolvedRoom, now);

        Optional<Call> existing = callRepository.findFirstByCalleeIdentityAndRoomNameAndStateAndCreatedAtAfter(
                calleeIdentity, resolvedRoom, CallState.RINGING, now.minusSeconds(DEDUP_WINDOW_SECONDS));

        Call call;
        boolean deduped = existing.isPresent();
        if (deduped) {
            // 콜 재사용 — 푸시만 재전송 (멱등). 게이트 키는 (callee, room)이라 caller가 달라도
            // 기존 콜에 합류하며, 이때 이름 변경은 저장되지 않는다 — 원본 동일 동작
            call = existing.get();
        } else {
            User caller = userRepository.upsert(callerIdentity, callerName);
            User callee = userRepository.upsert(calleeIdentity, null);
            call = callRepository.save(
                    Call.ring(callerIdentity, calleeIdentity, caller, callee, resolvedRoom, now));
        }

        InviteCallResponse.Push push = sendInvitePush(call, callerIdentity, callerName,
                calleeIdentity, resolvedRoom, now);
        log.info("invite caller={} callee={} room={} deduped={} sent={} failed={}",
                callerIdentity, calleeIdentity, resolvedRoom, deduped, push.sent(), push.failed());
        return new InviteCallResponse(String.valueOf(call.getId()), resolvedRoom,
                call.getState().wireName(), deduped, push);
    }

    @Transactional
    public CallResponse answer(UUID callId) {
        Call call = callRepository.findById(callId)
                .orElseThrow(() -> new CallNotFoundException(callId));
        call.answer(clock.instant());
        return CallResponse.from(call);
    }

    @Transactional
    public CallResponse end(UUID callId) {
        Call call = callRepository.findById(callId)
                .orElseThrow(() -> new CallNotFoundException(callId));
        call.end(clock.instant());
        triggerAnalysis(callId);
        return CallResponse.from(call);
    }

    /** fire-and-forget — 분석 실패가 종료를 실패시키지 않는다 (원본 triggerCallAnalysis 대응) */
    private void triggerAnalysis(UUID callId) {
        try {
            callAnalyzer.analyze(callId);
        } catch (Exception e) {
            log.warn("call analysis trigger failed callId={}", callId, e);
        }
    }

    /**
     * PushSender 계약("예외 금지")이 어겨져도 invite 트랜잭션(방·유저·콜 생성)을 지킨다 —
     * 이미 울린 폰의 콜 행이 롤백되면 존재하지 않는 통화가 벨을 울리는 최악이 된다.
     * 어댑터 버그는 삼키지 않고 error 로그로 드러낸다.
     */
    private PushResult sendSafely(PushRequest request) {
        try {
            return pushSender.send(request);
        } catch (Exception e) {
            log.error("push sender violated no-throw contract type={}", request.type(), e);
            return PushResult.empty();
        }
    }

    private InviteCallResponse.Push sendInvitePush(Call call, String callerIdentity, String callerName,
                                                   String calleeIdentity, String roomName, Instant now) {
        List<PushToken> voipTokens = new ArrayList<>();
        List<PushToken> alertTokens = new ArrayList<>();
        for (Device device : deviceRepository.findPushableByUserIdentity(calleeIdentity)) {
            if (device.isSupportsCallkit() && device.getVoipToken() != null) {
                voipTokens.add(new PushToken(device.getVoipToken(), device.getEnv()));
            } else if (device.getApnsToken() != null) {
                alertTokens.add(new PushToken(device.getApnsToken(), device.getEnv()));
            }
            // voip 토큰만 있고 CallKit 미지원(apns 없음)인 디바이스는 어느 경로로도 못 보낸다 — 원본 동일
        }

        String callerDisplayName = callerName != null ? callerName : callerIdentity;
        Map<String, Object> payload = Map.of(
                "callId", String.valueOf(call.getId()),
                "roomName", roomName,
                "callerName", callerDisplayName,
                "callerIdentity", callerIdentity);

        List<String> invalidTokens = new ArrayList<>();
        PushResult voipResult = PushResult.empty();
        if (!voipTokens.isEmpty()) {
            voipResult = sendSafely(PushRequest.voip(voipTokens, payload));
            for (String token : voipResult.invalidTokens()) {
                deviceRepository.findByVoipToken(token).forEach(d -> d.invalidateVoipToken(now));
            }
            invalidTokens.addAll(voipResult.invalidTokens());
        }

        PushResult alertResult = PushResult.empty();
        if (!alertTokens.isEmpty()) {
            alertResult = sendSafely(PushRequest.alert(alertTokens,
                    "수신 전화", callerDisplayName + "님이 전화 중", payload,
                    "INCOMING_CALL", "ringtone.caf", "time-sensitive"));
            for (String token : alertResult.invalidTokens()) {
                deviceRepository.findByApnsToken(token).forEach(d -> d.invalidateApnsToken(now));
            }
            invalidTokens.addAll(alertResult.invalidTokens());
        }

        return new InviteCallResponse.Push(
                voipResult.sent() + alertResult.sent(),
                voipResult.failed() + alertResult.failed(),
                invalidTokens,
                new InviteCallResponse.Stat(voipResult.sent(), voipResult.failed()),
                new InviteCallResponse.Stat(alertResult.sent(), alertResult.failed()));
    }
}
