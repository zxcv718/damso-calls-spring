package com.damso.calls.user;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class UserRepositoryTest {

    @Autowired
    UserRepository userRepository;

    @Test
    void 없는_identity면_새_유저를_만든다() {
        User user = userRepository.upsert("callee-1", null);

        assertThat(user.getId()).isNotNull();
        assertThat(user.getIdentity()).isEqualTo("callee-1");
        assertThat(user.getDisplayName()).isNull();
    }

    @Test
    void 있는_identity면_같은_유저를_반환하고_displayName을_갱신한다() {
        User first = userRepository.upsert("caller-1", "원래이름");

        User second = userRepository.upsert("caller-1", "새이름");

        assertThat(second.getId()).isEqualTo(first.getId());
        assertThat(second.getDisplayName()).isEqualTo("새이름");
    }

    @Test
    void displayName이_빈_문자열이면_빈_문자열로_갱신된다() {
        // 원본 `displayName ?? undefined` 대응 — null만 무시하고 ''는 그대로 적용된다
        userRepository.upsert("caller-1", "원래이름");

        User result = userRepository.upsert("caller-1", "");

        assertThat(result.getDisplayName()).isEmpty();
    }

    @Test
    void displayName이_null이면_기존_이름을_유지한다() {
        userRepository.upsert("caller-1", "원래이름");

        User result = userRepository.upsert("caller-1", null);

        assertThat(result.getDisplayName()).isEqualTo("원래이름");
    }
}
