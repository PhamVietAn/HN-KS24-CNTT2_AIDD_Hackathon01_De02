package com.lenshub.repository;

import com.lenshub.model.Rental;
import com.lenshub.model.RentalStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RentalRepository extends JpaRepository<Rental, Long> {
  List<Rental> findAllByOrderByIdAsc();

  List<Rental> findByDeviceIdAndStatusIn(Long deviceId, List<RentalStatus> statuses);
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select e from Rental e where e.id = :id")
  Optional<Rental> findLockedById(@Param("id") Long id);

  @Query("select r.device.id from Rental r where r.id = :id")
  Optional<Long> findDeviceId(@Param("id") Long id);
}
