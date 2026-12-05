package vn.edu.mushroom.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import vn.edu.mushroom.entity.DeviceCommand;

import java.util.List;
import java.util.Optional;

@Repository
public interface DeviceCommandRepository extends JpaRepository<DeviceCommand, Integer> {
    boolean existsByDeviceIdAndStatus(Integer deviceId, vn.edu.mushroom.entity.enums.CommandStatus status);
    List<DeviceCommand> findByStatusAndCreatedAtBefore(vn.edu.mushroom.entity.enums.CommandStatus status, java.time.OffsetDateTime cutoff);
    Optional<DeviceCommand> findByCommandId(String commandId);

    @Query("SELECT dc FROM DeviceCommand dc " +
           "LEFT JOIN FETCH dc.issuedBy " +
           "WHERE dc.device.id = :deviceId " +
           "ORDER BY dc.createdAt DESC")
    List<DeviceCommand> findByDeviceIdOrderByCreatedAtDesc(@Param("deviceId") Integer deviceId);
}
