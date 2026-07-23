package com.damso.calls;

import com.damso.calls.call.Call;
import com.damso.calls.call.CallFixture;
import com.damso.calls.call.CallState;
import com.damso.calls.device.Device;
import com.damso.calls.room.Room;
import com.damso.calls.user.User;
import jakarta.persistence.PersistenceException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
class EntityMappingTest {

    @Autowired
    TestEntityManager em;

    @Test
    void 엔티티_4개가_저장_후_재조회된다() {
        User caller = em.persist(new User("caller-1", "발신자"));
        User callee = em.persist(new User("callee-1", null));
        Call call = em.persist(Call.ring("caller-1", "callee-1", caller, callee, "room-1", CallFixture.NOW));
        Room room = em.persist(new Room("room-1", CallFixture.NOW));
        Device device = em.persist(new Device("callee-1", "apns-1", "voip-1", true, "prod"));
        em.flush();
        em.clear();

        Call foundCall = em.find(Call.class, call.getId());
        assertThat(foundCall.getState()).isEqualTo(CallState.RINGING);
        assertThat(foundCall.getCreatedAt()).isEqualTo(CallFixture.NOW);
        assertThat(foundCall.getCallerUser().getIdentity()).isEqualTo("caller-1");
        assertThat(foundCall.getCallerUser().getDisplayName()).isEqualTo("발신자");
        assertThat(foundCall.getCalleeUser().getIdentity()).isEqualTo("callee-1");

        assertThat(em.find(Room.class, room.getName()).getCreatedAt()).isEqualTo(CallFixture.NOW);

        Device foundDevice = em.find(Device.class, device.getId());
        assertThat(foundDevice.getUserIdentity()).isEqualTo("callee-1");
        assertThat(foundDevice.getApnsToken()).isEqualTo("apns-1");
        assertThat(foundDevice.getVoipToken()).isEqualTo("voip-1");
        assertThat(foundDevice.getEnv()).isEqualTo("prod");
        assertThat(foundDevice.isSupportsCallkit()).isTrue();
        assertThat(foundDevice.getInvalidatedAt()).isNull();
    }

    @Test
    void identity가_중복된_User는_저장할_수_없다() {
        em.persist(new User("dup-1", null));
        em.flush();
        em.persist(new User("dup-1", "다른이름"));

        assertThatThrownBy(() -> em.flush())
                .isInstanceOf(PersistenceException.class);
    }

    @Test
    void 토큰이_둘_다_없는_디바이스도_저장된다() {
        Device device = em.persist(new Device("callee-1", null, null, false, "prod"));
        em.flush();
        em.clear();

        Device found = em.find(Device.class, device.getId());
        assertThat(found.getApnsToken()).isNull();
        assertThat(found.getVoipToken()).isNull();
        assertThat(found.isSupportsCallkit()).isFalse();
    }
}
