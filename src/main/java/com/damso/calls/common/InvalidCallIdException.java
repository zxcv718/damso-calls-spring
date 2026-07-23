package com.damso.calls.common;

public class InvalidCallIdException extends RuntimeException {

    public InvalidCallIdException(String raw) {
        super("invalid callId: " + raw);
    }
}
