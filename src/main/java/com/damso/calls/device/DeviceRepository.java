package com.damso.calls.device;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface DeviceRepository extends JpaRepository<Device, UUID> {

    /** 원본 listAllDevicesByIdentity 대응 — 토큰이 하나라도 있는 디바이스만 */
    @Query("""
            select d from Device d
            where d.userIdentity = :identity
              and (d.apnsToken is not null or d.voipToken is not null)
            """)
    List<Device> findPushableByUserIdentity(@Param("identity") String identity);

    List<Device> findByApnsToken(String apnsToken);

    List<Device> findByVoipToken(String voipToken);
}
