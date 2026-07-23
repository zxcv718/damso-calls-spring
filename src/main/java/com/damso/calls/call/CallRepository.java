package com.damso.calls.call;

import com.damso.calls.user.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface CallRepository extends JpaRepository<Call, UUID> {

    /** 원본 findRinging 대응 — 락 없는 30초 시간창 중복 게이트의 판정 쿼리 */
    Optional<Call> findFirstByCalleeIdentityAndRoomNameAndStateAndCreatedAtAfter(
            String calleeIdentity, String roomName, CallState state, Instant cutoff);

    /** Gate 2 — answered만 "통화 중"으로 간주한다 (ringing은 벨일 뿐 통화가 아님) */
    @Query("""
            select count(c) > 0 from Call c
            where (c.callerUser = :user or c.calleeUser = :user)
              and c.state = com.damso.calls.call.CallState.ANSWERED
              and c.endedAt is null
            """)
    boolean existsActiveAnsweredBy(@Param("user") User user);

    /** Gate 2 — 용량 판정은 반대로 ringing도 슬롯 점유로 센다 (벨 시점에 이미 자원 사용) */
    long countByStateNotAndEndedAtIsNull(CallState state);
}
