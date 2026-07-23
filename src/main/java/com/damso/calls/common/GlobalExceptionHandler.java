package com.damso.calls.common;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    /** 잘못된 상태 전이를 설계로 차단한 결과가 409로 드러난다 (원본엔 없는 포팅 개선) */
    @ExceptionHandler(InvalidCallStateException.class)
    public ResponseEntity<Map<String, Object>> handleInvalidState(InvalidCallStateException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("statusCode", 409, "code", "INVALID_CALL_STATE", "message", e.getMessage()));
    }

    @ExceptionHandler(CallNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleNotFound(CallNotFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("statusCode", 404, "message", "Call not found"));
    }

    /** 원본 Nest HttpException 400 형식 대응 — {statusCode, message} */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(error -> error.getDefaultMessage())
                .orElse("validation failed");
        return ResponseEntity.badRequest()
                .body(Map.of("statusCode", 400, "message", message));
    }

    /** callId가 UUID 형식이 아닐 때 — 원본(500)과 달리 400 명시 응답 (포팅 개선). 광역 IAE 핸들러는 두지 않는다 — 서버 버그가 400으로 은폐되지 않게 */
    @ExceptionHandler(InvalidCallIdException.class)
    public ResponseEntity<Map<String, Object>> handleInvalidCallId(InvalidCallIdException e) {
        return ResponseEntity.badRequest()
                .body(Map.of("statusCode", 400, "message", "invalid callId"));
    }

    /** Gate 2 — 원본 응답 shape 그대로: {success:false, error:{code, message}} */
    @ExceptionHandler(CallAlreadyActiveException.class)
    public ResponseEntity<Map<String, Object>> handleAlreadyActive(CallAlreadyActiveException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("success", false,
                        "error", Map.of("code", "CALL_ALREADY_ACTIVE", "message", e.getMessage())));
    }

    @ExceptionHandler(ServerAtCapacityException.class)
    public ResponseEntity<Map<String, Object>> handleAtCapacity(ServerAtCapacityException e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Map.of("success", false,
                        "error", Map.of("code", "SERVER_AT_CAPACITY", "message", e.getMessage())));
    }
}
