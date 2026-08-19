package com.dentaflow.repository;

import com.dentaflow.domain.billing.PatientCredit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface PatientCreditRepository extends JpaRepository<PatientCredit, UUID> {

    List<PatientCredit> findByPatientIdOrderByTransactionDateDesc(UUID patientId);
}
