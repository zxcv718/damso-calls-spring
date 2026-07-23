package com.damso.calls.analysis;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class LoggingCallAnalyzer implements CallAnalyzer {

    private static final Logger log = LoggerFactory.getLogger(LoggingCallAnalyzer.class);

    @Async
    @Override
    public void analyze(UUID callId) {
        log.info("call analysis triggered callId={}", callId);
    }
}
