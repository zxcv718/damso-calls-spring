package com.damso.calls.common;

import java.util.UUID;

public class CallNotFoundException extends RuntimeException {

    public CallNotFoundException(UUID callId) {
        super("call not found: " + callId);
    }
}
