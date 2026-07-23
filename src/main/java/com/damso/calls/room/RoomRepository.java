package com.damso.calls.room;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;

public interface RoomRepository extends JpaRepository<Room, String> {

    /**
     * 원본 createRoomIfMissing 대응.
     * Room은 자연키(name)라 save()가 항상 merge로 라우팅되어 기존 createdAt을 덮어쓰므로
     * 반드시 조회를 선행한다.
     */
    default Room createIfMissing(String name, Instant now) {
        return findById(name).orElseGet(() -> save(new Room(name, now)));
    }
}
