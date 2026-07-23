package com.damso.calls.rtc;

import com.damso.calls.common.CallAlreadyActiveException;
import com.damso.calls.common.ServerAtCapacityException;
import com.damso.calls.rtc.dto.RtcTokenResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(RtcTokenController.class)
class RtcTokenControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    RtcTokenService rtcTokenService;

    @Test
    void 토큰_발급_성공_계약() throws Exception {
        when(rtcTokenService.issueToken("callee-1", null, "room-1", false))
                .thenReturn(new RtcTokenResponse("fake-token-callee-1", "room-1"));

        mockMvc.perform(post("/v1/rtc/token").contentType(APPLICATION_JSON)
                        .content("""
                                {"identity":"callee-1","roomName":"room-1"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").value("fake-token-callee-1"))
                .andExpect(jsonPath("$.roomName").value("room-1"));
    }

    @Test
    void 통화_중이면_409_원본_shape이다() throws Exception {
        when(rtcTokenService.issueToken(anyString(), any(), anyString(), anyBoolean()))
                .thenThrow(new CallAlreadyActiveException());

        mockMvc.perform(post("/v1/rtc/token").contentType(APPLICATION_JSON)
                        .content("""
                                {"identity":"callee-1","roomName":"room-1"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("CALL_ALREADY_ACTIVE"))
                .andExpect(jsonPath("$.error.message").value("이미 진행 중인 통화가 있습니다."));
    }

    @Test
    void 용량_초과면_503_원본_shape이다() throws Exception {
        when(rtcTokenService.issueToken(anyString(), any(), anyString(), anyBoolean()))
                .thenThrow(new ServerAtCapacityException());

        mockMvc.perform(post("/v1/rtc/token").contentType(APPLICATION_JSON)
                        .content("""
                                {"identity":"callee-1","roomName":"room-1"}
                                """))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("SERVER_AT_CAPACITY"));
    }
}
