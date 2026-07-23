package com.damso.calls.call;

import com.damso.calls.call.dto.CallHistoryRow;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

// @MybatisTest는 Hibernate DDL을 띄우지 않아 테이블이 없으므로, 전체 컨텍스트(H2 create-drop)로 검증
@SpringBootTest
@Transactional
class CallHistoryMapperTest {

    private static final Instant NOW = Instant.parse("2026-07-23T12:00:00Z");

    @Autowired
    CallRepository callRepository;

    @Autowired
    CallHistoryMapper callHistoryMapper;

    @Test
    void 수신자_기준_통화_이력을_최신순으로_조회한다() {
        Call ended = Call.ring("caller-1", "callee-1", null, null, "room-1", NOW);
        ended.answer(NOW.plusSeconds(3));
        ended.end(NOW.plusSeconds(63));
        callRepository.save(ended);
        Call missed = Call.ring("caller-1", "callee-1", null, null, "room-2", NOW.plusSeconds(100));
        missed.end(NOW.plusSeconds(130));
        callRepository.save(missed);
        Call live = Call.ring("caller-1", "callee-1", null, null, "room-4", NOW.plusSeconds(200));
        live.answer(NOW.plusSeconds(203));
        callRepository.save(live);
        callRepository.save(Call.ring("caller-1", "other", null, null, "room-3", NOW));
        callRepository.flush();

        List<CallHistoryRow> rows = callHistoryMapper.findByCalleeIdentity("callee-1");

        assertThat(rows).hasSize(3);
        // 이력 쿼리엔 state 필터가 없다 — 진행 중(미종료) 통화도 나타나며 duration은 null
        assertThat(rows.get(0).roomName()).isEqualTo("room-4");
        assertThat(rows.get(0).state()).isEqualTo("ANSWERED");
        assertThat(rows.get(0).durationSeconds()).isNull();
        // 부재중 — 0초가 아니라 null
        assertThat(rows.get(1).roomName()).isEqualTo("room-2");
        assertThat(rows.get(1).durationSeconds()).isNull();
        // 완료 통화는 전체 행 고정 — @Select 컬럼과 record 슬롯의 스왑 회귀 방지
        CallHistoryRow completed = rows.get(2);
        assertThat(completed.id()).isEqualTo(ended.getId());
        assertThat(completed.callerIdentity()).isEqualTo("caller-1");
        assertThat(completed.calleeIdentity()).isEqualTo("callee-1");
        assertThat(completed.roomName()).isEqualTo("room-1");
        assertThat(completed.state()).isEqualTo("ENDED");
        assertThat(completed.createdAt()).isEqualTo(NOW);
        assertThat(completed.durationSeconds()).isEqualTo(60L);
    }
}
