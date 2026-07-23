package com.damso.calls.rtc;

import com.damso.calls.call.CallRepository;
import com.damso.calls.call.CallState;
import com.damso.calls.common.CallAlreadyActiveException;
import com.damso.calls.common.ServerAtCapacityException;
import com.damso.calls.rtc.dto.RtcTokenResponse;
import com.damso.calls.user.User;
import com.damso.calls.user.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 원본 rtc-token.service의 어드미션 게이트(Gate 2)만 최소 포팅.
 * LiveKit 토큰 발급·인증·pre-warm은 범위 외 — 검사 로직과 409/503 계약만 재현 (README 명기).
 * maxConcurrentCalls는 원본 CallSlotConfig 테이블 설정값을 프로퍼티로 단순화.
 */
@Service
public class RtcTokenService {

    private final CallRepository callRepository;
    private final UserRepository userRepository;
    private final int maxConcurrentCalls;

    public RtcTokenService(CallRepository callRepository, UserRepository userRepository,
                           @Value("${damso.calls.max-concurrent-calls:50}") int maxConcurrentCalls) {
        this.callRepository = callRepository;
        this.userRepository = userRepository;
        this.maxConcurrentCalls = maxConcurrentCalls;
    }

    /**
     * isScheduledCall: 원본의 "예약 room ringing 제외" 파라미터.
     * 통화 중 판정이 answered만 보므로 ringing은 애초에 걸리지 않는다 —
     * 원본도 사실상 dead 조건임을 주석으로 인정했고, 계약 대응을 위해 시그니처만 유지한다.
     */
    @Transactional
    public RtcTokenResponse issueToken(String identity, String name, String roomName, boolean isScheduledCall) {
        // 인증은 범위 외 — 원본의 인증-후-upsert를 단순화.
        // 409/503 거절 시 이 upsert는 tx 롤백으로 사라진다 — 무tx로 잔존시키는 원본과 다른 방향의 편차 (의도적, README 명기)
        User user = userRepository.upsert(identity, name);

        if (callRepository.existsActiveAnsweredBy(user)) {
            throw new CallAlreadyActiveException();
        }
        if (callRepository.countByStateNotAndEndedAtIsNull(CallState.ENDED) >= maxConcurrentCalls) {
            throw new ServerAtCapacityException();
        }
        return new RtcTokenResponse("fake-token-" + identity, roomName);
    }
}
