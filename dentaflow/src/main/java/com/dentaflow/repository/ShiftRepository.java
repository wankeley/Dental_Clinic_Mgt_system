package com.dentaflow.repository;

import com.dentaflow.domain.scheduling.Shift;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

@Repository
public interface ShiftRepository extends JpaRepository<Shift, UUID> {

    List<Shift> findByUserIdAndShiftDateBetweenOrderByShiftDateAsc(UUID userId, LocalDate from, LocalDate to);

    List<Shift> findByShiftDateOrderByStartTimeAsc(LocalDate shiftDate);

    List<Shift> findByUserIdAndShiftDateAndStatusNot(UUID userId, LocalDate shiftDate, Shift.Status excludeStatus);

    @Query("SELECT s FROM Shift s WHERE s.user.id = :userId AND s.shiftDate = :date " +
           "AND s.status != 'CANCELLED' AND s.deletedAt IS NULL " +
           "AND s.startTime <= :time AND s.endTime > :time")
    List<Shift> findActiveShiftCoveringTime(@Param("userId") UUID userId,
                                            @Param("date") LocalDate date,
                                            @Param("time") LocalTime time);

    @Query("SELECT s FROM Shift s WHERE s.user.id = :userId AND s.shiftDate = :date " +
           "AND s.status != 'CANCELLED' AND s.deletedAt IS NULL ORDER BY s.startTime ASC")
    List<Shift> findActiveShiftsForDate(@Param("userId") UUID userId, @Param("date") LocalDate date);
}
