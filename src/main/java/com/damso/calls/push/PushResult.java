package com.damso.calls.push;

import java.util.List;

public record PushResult(int sent, int failed, List<String> invalidTokens) {

    public PushResult {
        invalidTokens = List.copyOf(invalidTokens); // null 리스트·null 원소를 생성 시점에 소리 나게 거부 + 불변화
    }

    public static PushResult empty() {
        return new PushResult(0, 0, List.of());
    }
}
