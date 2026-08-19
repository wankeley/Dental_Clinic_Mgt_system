package com.dentaflow.repository;

import com.dentaflow.domain.patient.Patient;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PatientRepository extends JpaRepository<Patient, UUID>, JpaSpecificationExecutor<Patient> {

    Optional<Patient> findByEmailAndDeletedAtIsNull(String email);

    Optional<Patient> findByPhoneAndDeletedAtIsNull(String phone);

    Optional<Patient> findByFirstNameIgnoreCaseAndLastNameIgnoreCaseAndPhoneAndDeletedAtIsNull(String firstName, String lastName, String phone);

    boolean existsByEmailAndDeletedAtIsNull(String email);

    boolean existsByPhoneAndDeletedAtIsNull(String phone);

    Optional<Patient> findByMrnAndDeletedAtIsNull(String mrn);

    long countByMrnStartingWithAndDeletedAtIsNull(String prefix);

    long countByMrnStartingWith(String prefix);

    /** Count all non-deleted (active) patients */
    long countByDeletedAtIsNull();

    /** Count non-deleted patients whose record was created within the given window */
    long countByCreatedAtBetweenAndDeletedAtIsNull(LocalDateTime from, LocalDateTime to);
}
