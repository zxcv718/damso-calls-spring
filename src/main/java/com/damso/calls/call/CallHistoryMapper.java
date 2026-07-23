package com.damso.calls.call;

import com.damso.calls.call.dto.CallHistoryRow;
import com.damso.calls.call.dto.DailyCallAggregateRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.Instant;
import java.util.List;

/** 조회는 SQL 명시형(MyBatis), 도메인 상태 변경은 JPA — 병행 구조의 조회 측 (스펙 §3) */
@Mapper
public interface CallHistoryMapper {

    @Select("""
            select id, caller_identity, callee_identity, room_name, state,
                   created_at, answered_at, ended_at
            from calls
            where callee_identity = #{calleeIdentity}
            order by created_at desc
            """)
    List<CallHistoryRow> findByCalleeIdentity(String calleeIdentity);

    /**
     * 결산 집계 — ENDED만, [from, to) 생성 기준. duration은 answered_at 있는 건만 합산.
     * CallHistoryRow는 행 단위라 duration을 Java에서 계산하지만, 여기는 집계(SUM)가 본질이라
     * 행 전체를 끌어와 Java에서 합산하는 대신 SQL에 둔다 — 의도적 예외 (extract(epoch)는 PG·H2 공용 확인).
     */
    @Select("""
            select callee_identity,
                   count(*) as total_calls,
                   count(answered_at) as completed_calls,
                   count(*) - count(answered_at) as missed_calls,
                   coalesce(sum(case when answered_at is not null
                       then cast(extract(epoch from ended_at) as bigint)
                          - cast(extract(epoch from answered_at) as bigint)
                       else 0 end), 0) as total_duration_seconds
            from calls
            where state = 'ENDED'
              and created_at >= #{from}
              and created_at < #{to}
            group by callee_identity
            order by callee_identity
            """)
    List<DailyCallAggregateRow> aggregateDaily(@Param("from") Instant from, @Param("to") Instant to);
}
