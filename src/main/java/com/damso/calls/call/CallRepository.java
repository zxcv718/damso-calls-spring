package com.damso.calls.call;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface CallRepository extends JpaRepository<Call, UUID> {

    /** 원본 findRinging 대응 — 락 없는 30초 시간창 중복 게이트의 판정 쿼리 */
    Optional<Call> findFirstByCalleeIdentityAndRoomNameAndStateAndCreatedAtAfter(
            String calleeIdentity, String roomName, CallState state, Instant cutoff);
}
