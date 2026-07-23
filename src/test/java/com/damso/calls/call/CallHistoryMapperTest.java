package com.damso.calls.call;

import com.damso.calls.call.dto.CallHistoryRow;
import com.damso.calls.call.dto.DailyCallAggregateRow;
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

    @Test
    void 기간_내_ENDED_콜을_수신자별로_집계한다() {
        Instant dayStart = Instant.parse("2026-07-22T00:00:00Z");
        // ward-1: 완료 2건(60초+30초), 부재중 1건
        Call done1 = Call.ring("g-1", "ward-1", null, null, "r1", dayStart.plusSeconds(100));
        done1.answer(dayStart.plusSeconds(103));
        done1.end(dayStart.plusSeconds(163));
        callRepository.save(done1);
        Call done2 = Call.ring("g-1", "ward-1", null, null, "r2", dayStart.plusSeconds(200));
        done2.answer(dayStart.plusSeconds(205));
        done2.end(dayStart.plusSeconds(235));
        callRepository.save(done2);
        Call missed1 = Call.ring("g-1", "ward-1", null, null, "r3", dayStart.plusSeconds(300));
        missed1.end(dayStart.plusSeconds(330));
        callRepository.save(missed1);
        // ward-2: 부재중 1건 + 경계 정각(from == created_at) 완료 1건 — >= 의미론 고정
        Call missed2 = Call.ring("g-1", "ward-2", null, null, "r4", dayStart.plusSeconds(400));
        missed2.end(dayStart.plusSeconds(430));
        callRepository.save(missed2);
        Call atFrom = Call.ring("g-1", "ward-2", null, null, "r7", dayStart);
        atFrom.answer(dayStart.plusSeconds(3));
        atFrom.end(dayStart.plusSeconds(33));
        callRepository.save(atFrom);
        // 집계 제외 대상: 기간 밖 ENDED, to 정각 생성(< 의미론), 기간 내 RINGING·ANSWERED(미종료)
        Call outside = Call.ring("g-1", "ward-1", null, null, "r5", dayStart.minusSeconds(10));
        outside.end(dayStart.plusSeconds(5));
        callRepository.save(outside);
        Call atTo = Call.ring("g-1", "ward-2", null, null, "r8", dayStart.plusSeconds(86400));
        atTo.end(dayStart.plusSeconds(86430));
        callRepository.save(atTo);
        callRepository.save(Call.ring("g-1", "ward-1", null, null, "r6", dayStart.plusSeconds(500)));
        Call inProgress = Call.ring("g-1", "ward-1", null, null, "r9", dayStart.plusSeconds(600));
        inProgress.answer(dayStart.plusSeconds(603));
        callRepository.save(inProgress);
        callRepository.flush();

        List<DailyCallAggregateRow> rows = callHistoryMapper.aggregateDaily(
                dayStart, dayStart.plusSeconds(86400));

        assertThat(rows).hasSize(2);
        DailyCallAggregateRow ward1 = rows.stream()
                .filter(r -> r.calleeIdentity().equals("ward-1")).findFirst().orElseThrow();
        assertThat(ward1.totalCalls()).isEqualTo(3);
        assertThat(ward1.completedCalls()).isEqualTo(2);
        assertThat(ward1.missedCalls()).isEqualTo(1);
        assertThat(ward1.totalDurationSeconds()).isEqualTo(90L); // 60 + 30, 부재중 제외
        DailyCallAggregateRow ward2 = rows.stream()
                .filter(r -> r.calleeIdentity().equals("ward-2")).findFirst().orElseThrow();
        assertThat(ward2.totalCalls()).isEqualTo(2);   // 경계 정각(from) 포함 확인
        assertThat(ward2.completedCalls()).isEqualTo(1);
        assertThat(ward2.missedCalls()).isEqualTo(1);
        assertThat(ward2.totalDurationSeconds()).isEqualTo(30L);
    }
}
