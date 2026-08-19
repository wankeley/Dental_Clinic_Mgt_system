package com.dentaflow.repository;

import com.dentaflow.domain.scheduling.ApprovalStatus;
import com.dentaflow.domain.scheduling.DentistAvailability;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

@Repository
public interface DentistAvailabilityRepository extends JpaRepository<DentistAvailability, UUID> {

    List<DentistAvailability> findByUserIdAndDayOfWeek(UUID userId, DayOfWeek dayOfWeek);

    List<DentistAvailability> findByUserIdAndIsActiveTrue(UUID userId);

    List<DentistAvailability> findByUserIdAndDeletedAtIsNull(UUID userId);

    List<DentistAvailability> findAllByDeletedAtIsNull();

    List<DentistAvailability> findByUserIdAndIsActiveTrueAndApprovalStatus(UUID userId, ApprovalStatus approvalStatus);

    @Query("SELECT CASE WHEN COUNT(da) > 0 THEN true ELSE false END FROM DentistAvailability da " +
           "WHERE da.user.id = :userId AND da.dayOfWeek = :dayOfWeek AND da.isActive = true " +
           "AND da.deletedAt IS NULL " +
           "AND ((da.startTime < :endTime AND da.endTime > :startTime))")
    boolean existsOverlapping(@Param("userId") UUID userId,
                              @Param("dayOfWeek") DayOfWeek dayOfWeek,
                              @Param("startTime") LocalTime startTime,
                              @Param("endTime") LocalTime endTime);
}
