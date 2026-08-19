package com.dentaflow.repository;

import com.dentaflow.domain.patient.Insurance;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface InsuranceRepository extends JpaRepository<Insurance, UUID> {

    Optional<Insurance> findByPatientId(UUID patientId);
}
