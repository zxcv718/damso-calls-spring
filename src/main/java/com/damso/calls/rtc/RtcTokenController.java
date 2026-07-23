package com.damso.calls.rtc;

import com.damso.calls.rtc.dto.RtcTokenRequest;
import com.damso.calls.rtc.dto.RtcTokenResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/rtc")
public class RtcTokenController {

    private final RtcTokenService rtcTokenService;

    public RtcTokenController(RtcTokenService rtcTokenService) {
        this.rtcTokenService = rtcTokenService;
    }

    @PostMapping("/token")
    @ResponseStatus(HttpStatus.CREATED) // 원본(Nest @Post 기본값 201) 재현
    public RtcTokenResponse token(@Valid @RequestBody RtcTokenRequest request) {
        return rtcTokenService.issueToken(request.identity().trim(),
                request.name() != null ? request.name().trim() : null,
                request.roomName().trim(), request.scheduledCall());
    }
}
