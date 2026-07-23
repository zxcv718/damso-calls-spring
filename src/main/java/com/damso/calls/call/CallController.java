package com.damso.calls.call;

import com.damso.calls.call.dto.CallIdRequest;
import com.damso.calls.call.dto.CallResponse;
import com.damso.calls.call.dto.InviteCallRequest;
import com.damso.calls.call.dto.InviteCallResponse;
import com.damso.calls.common.InvalidCallIdException;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** POST 성공 응답은 201 — 원본(NestJS @Post 기본값)의 실계약 재현 */
@RestController
@RequestMapping("/v1/calls")
public class CallController {

    private final CallService callService;

    public CallController(CallService callService) {
        this.callService = callService;
    }

    @PostMapping("/invite")
    @ResponseStatus(HttpStatus.CREATED)
    public InviteCallResponse invite(@Valid @RequestBody InviteCallRequest request) {
        return callService.invite(
                request.callerIdentity().trim(),
                request.callerName() != null ? request.callerName().trim() : null,
                request.calleeIdentity().trim(),
                request.roomName());
    }

    @PostMapping("/answer")
    @ResponseStatus(HttpStatus.CREATED)
    public CallResponse answer(@Valid @RequestBody CallIdRequest request) {
        return callService.answer(parseCallId(request.callId()));
    }

    @PostMapping("/end")
    @ResponseStatus(HttpStatus.CREATED)
    public CallResponse end(@Valid @RequestBody CallIdRequest request) {
        return callService.end(parseCallId(request.callId()));
    }

    /** UUID 파싱 실패만 전용 예외로 좁혀 400에 매핑 — 다른 계층의 IllegalArgumentException은 500으로 드러나게 */
    private UUID parseCallId(String raw) {
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException e) {
            throw new InvalidCallIdException(raw);
        }
    }
}
