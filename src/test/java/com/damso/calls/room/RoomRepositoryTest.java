package com.damso.calls.room;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class RoomRepositoryTest {

    private static final Instant NOW = Instant.parse("2026-07-23T12:00:00Z");

    @Autowired
    RoomRepository roomRepository;

    @Test
    void 없는_room이면_생성한다() {
        Room room = roomRepository.createIfMissing("room-1", NOW);

        assertThat(room.getName()).isEqualTo("room-1");
        assertThat(room.getCreatedAt()).isEqualTo(NOW);
    }

    @Test
    void 있는_room이면_createdAt을_덮어쓰지_않고_기존을_반환한다() {
        roomRepository.createIfMissing("room-1", NOW);

        Room again = roomRepository.createIfMissing("room-1", NOW.plusSeconds(60));

        assertThat(again.getCreatedAt()).isEqualTo(NOW);
    }
}
