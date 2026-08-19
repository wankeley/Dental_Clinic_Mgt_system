package com.dentaflow.repository;

import com.dentaflow.domain.queue.PatientCheckIn;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PatientCheckInRepository extends JpaRepository<PatientCheckIn, UUID> {

    List<PatientCheckIn> findByStatusInOrderByCheckInTimeAsc(List<PatientCheckIn.Status> statuses);

    Optional<PatientCheckIn> findByAppointmentId(UUID appointmentId);

    List<PatientCheckIn> findByPatientIdAndStatusIn(UUID patientId, List<PatientCheckIn.Status> statuses);

    long countByStatus(PatientCheckIn.Status status);

    @Query("SELECT c FROM PatientCheckIn c WHERE c.checkInTime >= :dayStart AND c.checkInTime < :dayEnd " +
           "AND c.deletedAt IS NULL ORDER BY c.checkInTime ASC")
    List<PatientCheckIn> findTodayOrderByCheckInTimeAsc(@Param("dayStart") LocalDateTime dayStart,
                                                        @Param("dayEnd") LocalDateTime dayEnd);

    @Query("SELECT c FROM PatientCheckIn c WHERE c.appointment.id = :appointmentId " +
           "AND c.status != :excludeStatus AND c.deletedAt IS NULL")
    Optional<PatientCheckIn> findByAppointmentIdAndStatusNot(@Param("appointmentId") UUID appointmentId,
                                                             @Param("excludeStatus") PatientCheckIn.Status excludeStatus);

    @Query("SELECT c FROM PatientCheckIn c WHERE c.status = 'COMPLETED' AND c.deletedAt IS NULL " +
           "ORDER BY c.completedTime DESC")
    List<PatientCheckIn> findRecentCompleted();

    @Query("SELECT c FROM PatientCheckIn c WHERE c.status IN ('CHECKED_IN', 'CALLED', 'IN_PROGRESS') " +
           "AND c.checkInTime >= :dayStart AND c.checkInTime < :dayEnd " +
           "AND c.deletedAt IS NULL ORDER BY c.appointment.isEmergency DESC, c.checkInTime ASC")
    List<PatientCheckIn> findActiveQueue(@Param("dayStart") LocalDateTime dayStart, 
                                         @Param("dayEnd") LocalDateTime dayEnd);

    @Query("SELECT c FROM PatientCheckIn c WHERE c.appointment.dentist.id = :dentistId " +
           "AND c.status IN ('CHECKED_IN', 'CALLED', 'IN_PROGRESS', 'COMPLETED') " +
           "AND c.checkInTime >= :dayStart AND c.checkInTime < :dayEnd " +
           "AND c.deletedAt IS NULL ORDER BY c.appointment.isEmergency DESC, c.checkInTime ASC")
    List<PatientCheckIn> findActiveDentistQueue(@Param("dentistId") UUID dentistId,
                                                @Param("dayStart") LocalDateTime dayStart,
                                                @Param("dayEnd") LocalDateTime dayEnd);
    @Query("SELECT c.appointment.id, c.checkInTime FROM PatientCheckIn c WHERE c.appointment.id IN :appointmentIds AND c.status != 'NO_SHOW'")
    List<Object[]> findCheckedInTimes(@Param("appointmentIds") List<UUID> appointmentIds);

    @Query("SELECT MAX(c.queuePosition) FROM PatientCheckIn c")
    Optional<Integer> findMaxQueuePosition();
}
