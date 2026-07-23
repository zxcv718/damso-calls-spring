package com.damso.calls.call;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class CallRepositoryTest {

    private static final Instant NOW = Instant.parse("2026-07-23T12:00:00Z");

    @Autowired
    CallRepository callRepository;

    private Optional<Call> findRinging(String callee, String room, Instant now) {
        return callRepository.findFirstByCalleeIdentityAndRoomNameAndStateAndCreatedAtAfter(
                callee, room, CallState.RINGING, now.minusSeconds(30));
    }

    @Test
    void 창_내_같은_수신자_같은_room의_ringing_콜이_잡힌다() {
        Call ringing = callRepository.save(Call.ring("caller-1", "callee-1", null, null, "room-1", NOW));

        Optional<Call> found = findRinging("callee-1", "room-1", NOW.plusSeconds(10));

        assertThat(found).isPresent();
        assertThat(found.get().getId()).isEqualTo(ringing.getId());
    }

    @Test
    void 창이_경과한_ringing_콜은_잡히지_않는다() {
        callRepository.save(Call.ring("caller-1", "callee-1", null, null, "room-1", NOW));

        Optional<Call> found = findRinging("callee-1", "room-1", NOW.plusSeconds(31));

        assertThat(found).isEmpty();
    }

    @Test
    void 정확히_30초_경과한_콜은_잡히지_않는다() {
        // cutoff == createdAt인 경계 — 원본의 strict `>` (gt) 의미론을 고정한다
        callRepository.save(Call.ring("caller-1", "callee-1", null, null, "room-1", NOW));

        Optional<Call> found = findRinging("callee-1", "room-1", NOW.plusSeconds(30));

        assertThat(found).isEmpty();
    }

    @Test
    void 다른_수신자나_다른_room이면_잡히지_않는다() {
        callRepository.save(Call.ring("caller-1", "callee-1", null, null, "room-1", NOW));

        assertThat(findRinging("callee-2", "room-1", NOW.plusSeconds(10))).isEmpty();
        assertThat(findRinging("callee-1", "room-2", NOW.plusSeconds(10))).isEmpty();
    }

    @Test
    void ringing이_아닌_콜은_잡히지_않는다() {
        Call answered = Call.ring("caller-1", "callee-1", null, null, "room-1", NOW);
        answered.answer(NOW.plusSeconds(3));
        callRepository.save(answered);

        assertThat(findRinging("callee-1", "room-1", NOW.plusSeconds(10))).isEmpty();
    }
}
