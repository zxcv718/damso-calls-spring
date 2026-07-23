package com.damso.calls.call;

import com.damso.calls.call.dto.CallHistoryRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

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
}
