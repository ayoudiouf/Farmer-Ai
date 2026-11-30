package sn.farmerai.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import sn.farmerai.model.GuestUsage;

import java.util.Optional;

public interface GuestUsageRepository extends JpaRepository<GuestUsage, Long> {
    Optional<GuestUsage> findByDeviceId(String deviceId);
}
