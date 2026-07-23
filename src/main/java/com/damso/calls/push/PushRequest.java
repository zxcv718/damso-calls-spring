package com.damso.calls.push;

import java.util.List;
import java.util.Map;

/** 원본 push.service sendPush 파라미터 대응 */
public record PushRequest(
        List<PushToken> tokens,
        PushType type,
        String title,
        String body,
        Map<String, Object> payload,
        String category,
        String sound,
        String interruptionLevel
) {
    public PushRequest {
        tokens = List.copyOf(tokens); // null 리스트·null 원소를 생성 시점에 소리 나게 거부 + 불변화
    }

    public static PushRequest voip(List<PushToken> tokens, Map<String, Object> payload) {
        return new PushRequest(tokens, PushType.VOIP, null, null, payload, null, null, null);
    }

    public static PushRequest alert(List<PushToken> tokens, String title, String body,
                                    Map<String, Object> payload, String category,
                                    String sound, String interruptionLevel) {
        return new PushRequest(tokens, PushType.ALERT, title, body, payload, category, sound, interruptionLevel);
    }
}
