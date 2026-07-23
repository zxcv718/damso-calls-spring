package com.damso.calls.batch;

import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.SimpleLock;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * LockProvider가 schema.sql의 shedlock 테이블과 실제로 맞물리는지 라운드트립 검증 —
 * provider-스키마 드리프트는 프로덕션 01:00에 "결산이 조용히 안 도는" 형태로만 드러나는 부류라
 * 실제 락 SQL을 한 번은 테스트에서 태운다.
 */
@SpringBootTest
class ShedLockProviderTest {

    @Autowired
    LockProvider lockProvider;

    @Test
    void 락은_획득_중복거부_해제_재획득_라운드트립이_된다() {
        LockConfiguration config = new LockConfiguration(
                Instant.now(), "roundtrip-test", Duration.ofMinutes(1), Duration.ZERO);

        Optional<SimpleLock> lock = lockProvider.lock(config);
        assertThat(lock).isPresent();

        assertThat(lockProvider.lock(config)).isEmpty(); // 같은 이름 중복 획득 거부

        lock.get().unlock();
        assertThat(lockProvider.lock(new LockConfiguration(
                Instant.now(), "roundtrip-test", Duration.ofMinutes(1), Duration.ZERO)))
                .isPresent(); // 해제 후 재획득
    }
}
