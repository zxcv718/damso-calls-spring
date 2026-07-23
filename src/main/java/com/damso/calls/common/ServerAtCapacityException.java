package com.damso.calls.common;

public class ServerAtCapacityException extends RuntimeException {

    public ServerAtCapacityException() {
        super("현재 서버가 혼잡합니다. 잠시 후 다시 시도해주세요.");
    }
}
