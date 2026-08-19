package com.dentaflow.repository;

import com.dentaflow.domain.billing.InsuranceClaim;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface InsuranceClaimRepository extends JpaRepository<InsuranceClaim, UUID> {
    List<InsuranceClaim> findByInvoiceId(UUID invoiceId);
    List<InsuranceClaim> findByPatientInsuranceId(UUID patientInsuranceId);
}
