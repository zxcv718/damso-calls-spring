package com.damso.calls.call;

import com.damso.calls.common.InvalidCallStateException;
import com.damso.calls.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "calls")
public class Call {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String callerIdentity;

    @Column(nullable = false)
    private String calleeIdentity;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "caller_user_id")
    private User callerUser;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "callee_user_id")
    private User calleeUser;

    @Column(nullable = false)
    private String roomName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CallState state;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant answeredAt;

    private Instant endedAt;

    protected Call() {
    }

    private Call(String callerIdentity, String calleeIdentity, User callerUser, User calleeUser,
                 String roomName, Instant now) {
        this.callerIdentity = Objects.requireNonNull(callerIdentity, "callerIdentity");
        this.calleeIdentity = Objects.requireNonNull(calleeIdentity, "calleeIdentity");
        this.callerUser = callerUser;
        this.calleeUser = calleeUser;
        this.roomName = Objects.requireNonNull(roomName, "roomName");
        this.state = CallState.RINGING;
        this.createdAt = Objects.requireNonNull(now, "now");
    }

    public static Call ring(String callerIdentity, String calleeIdentity, User callerUser, User calleeUser,
                            String roomName, Instant now) {
        return new Call(callerIdentity, calleeIdentity, callerUser, calleeUser, roomName, now);
    }

    /** RINGING 상태에서만 허용 */
    public void answer(Instant now) {
        Objects.requireNonNull(now, "now");
        if (state != CallState.RINGING) {
            throw new InvalidCallStateException("cannot answer call in state " + state);
        }
        this.state = CallState.ANSWERED;
        this.answeredAt = now;
    }

    /** RINGING·ANSWERED 상태에서만 허용 (RINGING에서의 end = 부재중 종료) */
    public void end(Instant now) {
        Objects.requireNonNull(now, "now");
        if (state != CallState.RINGING && state != CallState.ANSWERED) {
            throw new InvalidCallStateException("cannot end call in state " + state);
        }
        this.state = CallState.ENDED;
        this.endedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public String getCallerIdentity() {
        return callerIdentity;
    }

    public String getCalleeIdentity() {
        return calleeIdentity;
    }

    public User getCallerUser() {
        return callerUser;
    }

    public User getCalleeUser() {
        return calleeUser;
    }

    public String getRoomName() {
        return roomName;
    }

    public CallState getState() {
        return state;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getAnsweredAt() {
        return answeredAt;
    }

    public Instant getEndedAt() {
        return endedAt;
    }
}
