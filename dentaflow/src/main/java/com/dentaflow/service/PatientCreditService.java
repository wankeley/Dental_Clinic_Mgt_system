package com.dentaflow.service;

import com.dentaflow.domain.billing.PatientCredit;
import com.dentaflow.domain.patient.Patient;
import com.dentaflow.dto.PatientCreditDto;
import com.dentaflow.exception.BadRequestException;
import com.dentaflow.exception.ResourceNotFoundException;
import com.dentaflow.repository.PatientCreditRepository;
import com.dentaflow.repository.PatientRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class PatientCreditService {

    private final PatientCreditRepository patientCreditRepository;
    private final PatientRepository patientRepository;

    @Transactional
    public PatientCreditDto addCredit(UUID patientId, BigDecimal amount, String description) {
        Patient patient = patientRepository.findById(patientId)
                .filter(p -> !p.isDeleted())
                .orElseThrow(() -> new ResourceNotFoundException("Patient", "id", patientId));

        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("Credit amount must be positive");
        }

        PatientCredit credit = PatientCredit.builder()
                .patient(patient)
                .amount(amount)
                .transactionDate(LocalDate.now())
                .description(description != null ? description : "Credit added")
                .type(PatientCredit.CreditType.CREDIT)
                .build();

        credit = patientCreditRepository.save(credit);

        // Update patient balance
        BigDecimal currentBalance = patient.getCreditBalance() != null ? patient.getCreditBalance() : BigDecimal.ZERO;
        patient.setCreditBalance(currentBalance.add(amount));
        patientRepository.save(patient);

        return mapToDto(credit);
    }

    @Transactional
    public PatientCreditDto deductCredit(UUID patientId, BigDecimal amount, String description) {
        Patient patient = patientRepository.findById(patientId)
                .filter(p -> !p.isDeleted())
                .orElseThrow(() -> new ResourceNotFoundException("Patient", "id", patientId));

        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("Debit amount must be positive");
        }
        BigDecimal currentBalance = patient.getCreditBalance() != null ? patient.getCreditBalance() : BigDecimal.ZERO;
        if (currentBalance.compareTo(amount) < 0) {
            throw new BadRequestException("Insufficient credit balance");
        }

        PatientCredit debit = PatientCredit.builder()
                .patient(patient)
                .amount(amount)
                .transactionDate(LocalDate.now())
                .description(description != null ? description : "Credit deducted")
                .type(PatientCredit.CreditType.DEBIT)
                .build();

        debit = patientCreditRepository.save(debit);

        // Update patient balance
        patient.setCreditBalance(currentBalance.subtract(amount));
        patientRepository.save(patient);

        return mapToDto(debit);
    }

    @Transactional(readOnly = true)
    public List<PatientCreditDto> getCreditHistory(UUID patientId) {
        return patientCreditRepository.findByPatientIdOrderByTransactionDateDesc(patientId)
                .stream()
                .map(this::mapToDto)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public BigDecimal getCreditBalance(UUID patientId) {
        Patient patient = patientRepository.findById(patientId)
                .filter(p -> !p.isDeleted())
                .orElseThrow(() -> new ResourceNotFoundException("Patient", "id", patientId));
        return patient.getCreditBalance();
    }

    private PatientCreditDto mapToDto(PatientCredit credit) {
        return PatientCreditDto.builder()
                .id(credit.getId())
                .patientId(credit.getPatient().getId())
                .amount(credit.getAmount())
                .transactionDate(credit.getTransactionDate())
                .description(credit.getDescription())
                .type(credit.getType().name())
                .createdAt(credit.getCreatedAt())
                .build();
    }
}
