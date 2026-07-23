package com.damso.calls.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true)
    private String identity;

    private String displayName;

    protected User() {
    }

    public User(String identity, String displayName) {
        this.identity = Objects.requireNonNull(identity, "identity");
        this.displayName = displayName;
    }

    /** null이면 기존 이름 유지 (원본 upsert의 `displayName ?? undefined` 대응) */
    public void updateDisplayName(String displayName) {
        if (displayName != null) {
            this.displayName = displayName;
        }
    }

    public UUID getId() {
        return id;
    }

    public String getIdentity() {
        return identity;
    }

    public String getDisplayName() {
        return displayName;
    }
}
