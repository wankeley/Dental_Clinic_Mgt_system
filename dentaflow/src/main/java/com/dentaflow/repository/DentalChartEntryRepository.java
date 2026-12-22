package com.dentaflow.repository;

import com.dentaflow.domain.clinical.DentalChartEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface DentalChartEntryRepository extends JpaRepository<DentalChartEntry, UUID> {

    List<DentalChartEntry> findByPatientIdAndDeletedAtIsNullOrderByCreatedAtDesc(UUID patientId);

    List<DentalChartEntry> findByPatientIdOrderByCreatedAtDesc(UUID patientId);
}
