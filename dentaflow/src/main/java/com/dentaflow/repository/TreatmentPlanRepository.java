package com.dentaflow.repository;

import com.dentaflow.domain.clinical.TreatmentPlan;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface TreatmentPlanRepository extends JpaRepository<TreatmentPlan, UUID> {

    List<TreatmentPlan> findByPatientIdAndDeletedAtIsNullOrderByCreatedAtDesc(UUID patientId);

    long countByStatusInAndDeletedAtIsNull(Collection<TreatmentPlan.Status> statuses);
}
