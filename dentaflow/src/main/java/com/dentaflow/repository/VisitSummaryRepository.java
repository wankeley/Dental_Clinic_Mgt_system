package com.dentaflow.repository;

import com.dentaflow.domain.visit.VisitSummary;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface VisitSummaryRepository extends JpaRepository<VisitSummary, UUID> {

    @Query("SELECT v FROM VisitSummary v WHERE v.patient.id = :patientId ORDER BY v.createdAt DESC")
    List<VisitSummary> findByPatient_IdOrderByCreatedAtDesc(@Param("patientId") UUID patientId);

    Optional<VisitSummary> findByAppointmentId(UUID appointmentId);
}

