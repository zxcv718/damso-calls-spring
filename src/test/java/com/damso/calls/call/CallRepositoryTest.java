package com.damso.calls.call;

import com.damso.calls.user.User;
import com.damso.calls.user.UserRepository;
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

    @Autowired
    UserRepository userRepository;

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

    @Test
    void answered_통화에_참여_중인_유저를_판정한다() { // 시나리오 4행 근거
        User callee = userRepository.save(new User("callee-1", null));
        Call answered = Call.ring("caller-1", "callee-1", null, callee, "room-1", NOW);
        answered.answer(NOW.plusSeconds(3));
        callRepository.save(answered);

        assertThat(callRepository.existsActiveAnsweredBy(callee)).isTrue();
    }

    @Test
    void ringing만_있는_유저는_통화_중이_아니다() { // 시나리오 3행 근거 — answered만 통화로 간주
        User callee = userRepository.save(new User("callee-1", null));
        callRepository.save(Call.ring("caller-1", "callee-1", null, callee, "room-1", NOW));

        assertThat(callRepository.existsActiveAnsweredBy(callee)).isFalse();
    }

    @Test
    void 발신자로_참여한_answered_통화도_통화_중으로_판정한다() { // JPQL의 caller 분기 고정
        User caller = userRepository.save(new User("caller-1", null));
        Call answered = Call.ring("caller-1", "callee-1", caller, null, "room-1", NOW);
        answered.answer(NOW.plusSeconds(3));
        callRepository.save(answered);

        assertThat(callRepository.existsActiveAnsweredBy(caller)).isTrue();
    }

    @Test
    void ended_통화의_참여자는_다시_통화_중이_아니다() { // 생애주기 출구 — 종료 후 토큰 재발급 가능
        User callee = userRepository.save(new User("callee-1", null));
        Call ended = Call.ring("caller-1", "callee-1", null, callee, "room-1", NOW);
        ended.answer(NOW.plusSeconds(3));
        ended.end(NOW.plusSeconds(60));
        callRepository.save(ended);

        assertThat(callRepository.existsActiveAnsweredBy(callee)).isFalse();
    }

    @Test
    void 활성_콜_수는_ringing과_answered를_모두_센다() { // 시나리오 5행 근거 — 벨도 슬롯 점유
        callRepository.save(Call.ring("c1", "e1", null, null, "room-1", NOW));
        Call answered = Call.ring("c2", "e2", null, null, "room-2", NOW);
        answered.answer(NOW.plusSeconds(1));
        callRepository.save(answered);
        Call ended = Call.ring("c3", "e3", null, null, "room-3", NOW);
        ended.end(NOW.plusSeconds(1));
        callRepository.save(ended);

        assertThat(callRepository.countByStateNotAndEndedAtIsNull(CallState.ENDED)).isEqualTo(2);
    }
}
