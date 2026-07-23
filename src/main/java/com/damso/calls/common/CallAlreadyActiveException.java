package com.damso.calls.common;

public class CallAlreadyActiveException extends RuntimeException {

    public CallAlreadyActiveException() {
        super("이미 진행 중인 통화가 있습니다.");
    }
}
