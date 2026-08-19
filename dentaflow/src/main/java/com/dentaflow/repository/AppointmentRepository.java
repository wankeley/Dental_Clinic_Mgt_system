package com.dentaflow.repository;

import com.dentaflow.domain.appointment.Appointment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Repository
public interface AppointmentRepository extends JpaRepository<Appointment, UUID>, JpaSpecificationExecutor<Appointment> {

    List<Appointment> findByPatientIdOrderByStartTimeDesc(UUID patientId);

    List<Appointment> findByDentistIdAndStartTimeBetweenOrderByStartTimeAsc(
            UUID dentistId, LocalDateTime start, LocalDateTime end);

    /** Count today's appointments for a dentist (for dashboard availability check). */
    long countByDentistIdAndStartTimeBetween(UUID dentistId, LocalDateTime from, LocalDateTime to);

    @Query("SELECT CASE WHEN COUNT(a) > 0 THEN true ELSE false END FROM Appointment a " +
           "WHERE a.dentist.id = :dentistId AND a.status NOT IN ('CANCELLED', 'NO_SHOW', 'COMPLETED') " +
           "AND ((a.startTime < :endTime AND a.endTime > :startTime))")
    boolean existsConflictingDentistAppointment(@Param("dentistId") UUID dentistId,
                                                @Param("startTime") LocalDateTime startTime,
                                                @Param("endTime") LocalDateTime endTime);


    @Query("SELECT CASE WHEN COUNT(a) > 0 THEN true ELSE false END FROM Appointment a " +
           "WHERE a.treatmentRoom = :room AND a.status NOT IN ('CANCELLED', 'NO_SHOW', 'COMPLETED') " +
           "AND ((a.startTime < :endTime AND a.endTime > :startTime))")
    boolean existsConflictingRoomAppointment(@Param("room") String room,
                                             @Param("startTime") LocalDateTime startTime,
                                             @Param("endTime") LocalDateTime endTime);


    @Query("SELECT a FROM Appointment a LEFT JOIN ClinicalNote c ON c.appointment = a WHERE c IS NULL ORDER BY a.startTime DESC")
    List<Appointment> findAppointmentsWithoutNotes();

    @Query("SELECT COUNT(a) FROM Appointment a LEFT JOIN ClinicalNote c ON c.appointment = a WHERE c IS NULL")
    long countAppointmentsWithoutNotes();

    @Query("SELECT a FROM Appointment a WHERE a.priority = 'ROUTINE' AND a.status = 'SCHEDULED' " +
           "AND a.startTime > :minTime ORDER BY a.startTime ASC")
    List<Appointment> findBumpableRoutineAppointments(@Param("minTime") LocalDateTime minTime);

    /**
     * Returns COMPLETED appointments that have no PAID invoice linked to them yet.
     * Used by the receptionist "Ready to Bill" list.
     * Also checks the invoiceGenerated flag to prevent duplicate invoicing.
     */
    @Query("SELECT a FROM Appointment a " +
           "WHERE a.status = 'COMPLETED' " +
           "AND a.deletedAt IS NULL " +
           "AND a.invoiceGenerated = false " +
           "AND NOT EXISTS (SELECT i FROM Invoice i WHERE i.appointment = a AND i.status <> 'CANCELLED' AND i.deletedAt IS NULL) " +
           "ORDER BY a.startTime DESC")
    List<Appointment> findCompletedWithoutInvoice();

    /**
     * Returns COMPLETED appointments for a specific patient that have no PAID invoice yet.
     */
    @Query("SELECT a FROM Appointment a " +
           "WHERE a.status = 'COMPLETED' " +
           "AND a.patient.id = :patientId " +
           "AND a.deletedAt IS NULL " +
           "AND NOT EXISTS (SELECT i FROM Invoice i WHERE i.appointment = a AND i.status <> 'CANCELLED' AND i.deletedAt IS NULL) " +
           "ORDER BY a.startTime DESC")
    List<Appointment> findCompletedWithoutInvoiceByPatient(@Param("patientId") UUID patientId);

    /**
     * Find an appointment by ID, excluding soft-deleted records.
     */
    @Query("SELECT a FROM Appointment a WHERE a.id = :id AND a.deletedAt IS NULL")
    java.util.Optional<Appointment> findByIdAndDeletedAtIsNull(@Param("id") UUID id);

    /**
     * Find appointments for a specific dentist within a time range, excluding soft-deleted records.
     * Used for appointment due notifications.
     */
    @Query("SELECT a FROM Appointment a WHERE a.dentist.id = :dentistId AND a.startTime BETWEEN :start AND :end AND a.deletedAt IS NULL")
    List<Appointment> findByDentistIdAndStartTimeBetweenAndDeletedAtIsNull(
            @Param("dentistId") UUID dentistId,
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end);

    /**
     * Find all appointments within a time range, excluding soft-deleted records.
     * Used for appointment due notifications for non-dentist users.
     */
    @Query("SELECT a FROM Appointment a WHERE a.startTime BETWEEN :start AND :end AND a.deletedAt IS NULL")
    List<Appointment> findByStartTimeBetweenAndDeletedAtIsNull(
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end);
}
