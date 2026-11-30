package sn.farmerai.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import sn.farmerai.model.IpUsage;

import java.time.LocalDate;
import java.util.Optional;

public interface IpUsageRepository extends JpaRepository<IpUsage, Long> {
    Optional<IpUsage> findByIpAddressAndDateJour(String ipAddress, LocalDate dateJour);
}
