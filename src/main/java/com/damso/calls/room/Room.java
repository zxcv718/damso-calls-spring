package com.damso.calls.room;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;

@Entity
@Table(name = "rooms")
public class Room {

    @Id
    private String name;

    @Column(nullable = false)
    private Instant createdAt;

    protected Room() {
    }

    public Room(String name, Instant now) {
        this.name = Objects.requireNonNull(name, "name");
        this.createdAt = Objects.requireNonNull(now, "now");
    }

    public String getName() {
        return name;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
