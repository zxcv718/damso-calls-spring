package com.damso.calls.device;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "devices")
public class Device {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String userIdentity;

    private String apnsToken;

    private String voipToken;

    @Column(nullable = false)
    private boolean supportsCallkit;

    @Column(nullable = false)
    private String env;

    private Instant invalidatedAt;

    protected Device() {
    }

    public Device(String userIdentity, String apnsToken, String voipToken,
                  boolean supportsCallkit, String env) {
        this.userIdentity = Objects.requireNonNull(userIdentity, "userIdentity");
        this.apnsToken = apnsToken;
        this.voipToken = voipToken;
        this.supportsCallkit = supportsCallkit;
        this.env = Objects.requireNonNull(env, "env");
    }

    /** APNs 응답이 무효 토큰을 알려줬을 때 — 원본은 토큰만 null, 포팅은 시각도 기록 */
    public void invalidateApnsToken(Instant now) {
        Objects.requireNonNull(now, "now");
        this.apnsToken = null;
        this.invalidatedAt = now;
    }

    public void invalidateVoipToken(Instant now) {
        Objects.requireNonNull(now, "now");
        this.voipToken = null;
        this.invalidatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public String getUserIdentity() {
        return userIdentity;
    }

    public String getApnsToken() {
        return apnsToken;
    }

    public String getVoipToken() {
        return voipToken;
    }

    public boolean isSupportsCallkit() {
        return supportsCallkit;
    }

    public String getEnv() {
        return env;
    }

    public Instant getInvalidatedAt() {
        return invalidatedAt;
    }
}
