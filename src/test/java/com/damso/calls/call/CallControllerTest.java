package com.damso.calls.call;

import com.damso.calls.call.dto.CallResponse;
import com.damso.calls.call.dto.InviteCallResponse;
import com.damso.calls.common.CallNotFoundException;
import com.damso.calls.common.InvalidCallStateException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CallController.class)
class CallControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    CallService callService;

    @Test
    void invite는_camelCase_응답을_반환한다() throws Exception {
        when(callService.invite("caller-1", "발신자", "callee-1", "room-1"))
                .thenReturn(new InviteCallResponse("call-id-1", "room-1", "ringing", false,
                        new InviteCallResponse.Push(1, 0, List.of(),
                                new InviteCallResponse.Stat(1, 0), new InviteCallResponse.Stat(0, 0))));

        mockMvc.perform(post("/v1/calls/invite").contentType(APPLICATION_JSON)
                        .content("""
                                {"callerIdentity":"caller-1","callerName":"발신자","calleeIdentity":"callee-1","roomName":"room-1"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.callId").value("call-id-1"))
                .andExpect(jsonPath("$.state").value("ringing"))
                .andExpect(jsonPath("$.deduped").value(false))
                .andExpect(jsonPath("$.push.voip.sent").value(1));
    }

    @Test
    void invite에_calleeIdentity가_없으면_400이다() throws Exception {
        mockMvc.perform(post("/v1/calls/invite").contentType(APPLICATION_JSON)
                        .content("""
                                {"callerIdentity":"caller-1"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.statusCode").value(400))
                .andExpect(jsonPath("$.message").value("calleeIdentity is required"));
    }

    @Test
    void answer는_snake_case_응답을_반환한다() throws Exception {
        UUID id = UUID.randomUUID();
        when(callService.answer(id)).thenReturn(new CallResponse(
                id.toString(), "room-1", "caller-1", "callee-1", "answered",
                Instant.parse("2026-07-23T12:00:00Z"), Instant.parse("2026-07-23T12:00:03Z"), null));

        mockMvc.perform(post("/v1/calls/answer").contentType(APPLICATION_JSON)
                        .content("{\"callId\":\"" + id + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.room_name").value("room-1"))
                .andExpect(jsonPath("$.state").value("answered"))
                .andExpect(jsonPath("$.answered_at").exists());
    }

    @Test
    void 잘못된_전이는_409로_매핑된다() throws Exception {
        UUID id = UUID.randomUUID();
        when(callService.answer(any())).thenThrow(new InvalidCallStateException("cannot answer call in state ENDED"));

        mockMvc.perform(post("/v1/calls/answer").contentType(APPLICATION_JSON)
                        .content("{\"callId\":\"" + id + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.statusCode").value(409))
                .andExpect(jsonPath("$.code").value("INVALID_CALL_STATE"));
    }

    @Test
    void 없는_콜은_404로_매핑된다() throws Exception {
        UUID id = UUID.randomUUID();
        when(callService.end(any())).thenThrow(new CallNotFoundException(id));

        mockMvc.perform(post("/v1/calls/end").contentType(APPLICATION_JSON)
                        .content("{\"callId\":\"" + id + "\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.statusCode").value(404));
    }

    @Test
    void end는_snake_case_전필드를_직렬화한다() throws Exception {
        // @JsonProperty 이름 오타를 잡는 유일한 지점 — CallResponseTest는 필드 매핑만 고정한다
        UUID id = UUID.randomUUID();
        when(callService.end(id)).thenReturn(new CallResponse(
                id.toString(), "room-1", "caller-1", "callee-1", "ended",
                Instant.parse("2026-07-23T12:00:00Z"), Instant.parse("2026-07-23T12:00:03Z"),
                Instant.parse("2026-07-23T12:01:00Z")));

        mockMvc.perform(post("/v1/calls/end").contentType(APPLICATION_JSON)
                        .content("{\"callId\":\"" + id + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.state").value("ended"))
                .andExpect(jsonPath("$.caller_identity").value("caller-1"))
                .andExpect(jsonPath("$.callee_identity").value("callee-1"))
                .andExpect(jsonPath("$.created_at").exists())
                .andExpect(jsonPath("$.ended_at").exists());
    }

    @Test
    void callerIdentity가_공백뿐이면_400이다() throws Exception {
        mockMvc.perform(post("/v1/calls/invite").contentType(APPLICATION_JSON)
                        .content("""
                                {"callerIdentity":"  ","calleeIdentity":"callee-1"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("callerIdentity is required"));
    }

    @Test
    void callId가_UUID_형식이_아니면_400이다() throws Exception {
        mockMvc.perform(post("/v1/calls/answer").contentType(APPLICATION_JSON)
                        .content("{\"callId\":\"not-a-uuid\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.statusCode").value(400));
    }
}
