package com.damso.calls.user;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByIdentity(String identity);

    /**
     * 원본 upsertUser 대응 — displayName은 값이 있을 때만 갱신.
     * 갱신 분기도 save()를 명시한다: 트랜잭션 밖에서 호출되면 조회 결과가 detached라
     * dirty checking이 걸리지 않아 갱신이 조용히 유실되기 때문 (관리 상태에선 no-op).
     */
    default User upsert(String identity, String displayName) {
        return findByIdentity(identity)
                .map(user -> {
                    user.updateDisplayName(displayName);
                    return save(user);
                })
                .orElseGet(() -> save(new User(identity, displayName)));
    }
}
