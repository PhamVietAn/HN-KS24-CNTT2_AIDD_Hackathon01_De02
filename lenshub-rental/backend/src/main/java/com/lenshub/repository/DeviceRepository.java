package com.lenshub.repository;

import com.lenshub.model.Device;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DeviceRepository extends JpaRepository<Device, Long> {
  List<Device> findAllByOrderByIdAsc();
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select e from Device e where e.id = :id")
  Optional<Device> findLockedById(@Param("id") Long id);
}
