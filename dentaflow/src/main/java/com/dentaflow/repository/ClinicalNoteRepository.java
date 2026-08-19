package com.dentaflow.repository;

import com.dentaflow.domain.clinical.ClinicalNote;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ClinicalNoteRepository extends JpaRepository<ClinicalNote, UUID> {
    Optional<ClinicalNote> findByAppointmentId(UUID appointmentId);
    
    @Query("SELECT n.appointment.id FROM ClinicalNote n WHERE n.appointment.id IN :appointmentIds")
    List<UUID> findAppointmentIdsWithNotes(@Param("appointmentIds") List<UUID> appointmentIds);

    @Query("SELECT n FROM ClinicalNote n WHERE LOWER(n.appointment.patient.firstName) LIKE LOWER(CONCAT('%', :keyword, '%')) OR LOWER(n.appointment.patient.lastName) LIKE LOWER(CONCAT('%', :keyword, '%'))")
    Page<ClinicalNote> searchByPatientName(@Param("keyword") String keyword, Pageable pageable);

    @Query("SELECT n FROM ClinicalNote n " +
           "WHERE (CAST(:dateFrom AS date) IS NULL OR CAST(n.createdAt AS date) >= CAST(:dateFrom AS date)) " +
           "AND (CAST(:dateTo AS date) IS NULL OR CAST(n.createdAt AS date) <= CAST(:dateTo AS date)) " +
           "AND (:keyword IS NULL OR LOWER(n.appointment.patient.firstName) LIKE LOWER(CONCAT('%', :keyword, '%')) " +
           "OR LOWER(n.appointment.patient.lastName) LIKE LOWER(CONCAT('%', :keyword, '%')) " +
           "OR LOWER(n.appointment.dentist.firstName) LIKE LOWER(CONCAT('%', :keyword, '%')) " +
           "OR LOWER(n.appointment.dentist.lastName) LIKE LOWER(CONCAT('%', :keyword, '%')) " +
           "OR LOWER(n.notesContent) LIKE LOWER(CONCAT('%', :keyword, '%')))")
    Page<ClinicalNote> searchByKeywordAndDateRange(
            @Param("keyword") String keyword,
            @Param("dateFrom") LocalDate dateFrom,
            @Param("dateTo") LocalDate dateTo,
            Pageable pageable);

    long countByCreatedAtAfter(LocalDateTime date);

    @Query("SELECT COUNT(n) FROM ClinicalNote n WHERE size(n.attachments) > 0")
    long countByAttachmentsNotEmpty();

    @Query("SELECT n FROM ClinicalNote n WHERE n.appointment.patient.id = :patientId ORDER BY n.createdAt DESC")
    List<ClinicalNote> findByPatientId(@Param("patientId") UUID patientId);
}
