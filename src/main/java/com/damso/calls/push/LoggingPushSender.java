package com.damso.calls.push;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class LoggingPushSender implements PushSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingPushSender.class);

    @Override
    public PushResult send(PushRequest request) {
        for (PushToken token : request.tokens()) {
            log.info("push type={} env={} token={} title={} payload={}",
                    request.type(), token.env(), token.token(), request.title(), request.payload());
        }
        return new PushResult(request.tokens().size(), 0, List.of());
    }
}
