package com.damso.calls.user;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UserTest {

    @Test
    void identity가_null이면_예외가_발생한다() {
        assertThatThrownBy(() -> new User(null, "이름"))
                .isInstanceOf(NullPointerException.class);
    }
}
