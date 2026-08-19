package com.dentaflow.service;

import com.dentaflow.audit.AuditLogService;
import com.dentaflow.domain.patient.Patient;
import com.dentaflow.domain.patient.Insurance;
import com.dentaflow.dto.PagedResponse;
import com.dentaflow.dto.PatientRequestDto;
import com.dentaflow.dto.PatientResponseDto;
import com.dentaflow.exception.ResourceNotFoundException;
import com.dentaflow.exception.BadRequestException;
import com.dentaflow.filter.GenericSpecification;
import com.dentaflow.repository.AppointmentRepository;
import com.dentaflow.repository.InsuranceRepository;
import com.dentaflow.repository.PatientRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import java.time.format.DateTimeFormatter;

@Service
@RequiredArgsConstructor
@Slf4j
public class PatientService {

    private final PatientRepository patientRepository;
    private final InsuranceRepository insuranceRepository;
    private final AppointmentRepository appointmentRepository;
    private final AuditLogService auditLogService;

    @Transactional
    public PatientResponseDto createPatient(PatientRequestDto request) {


        Patient patient = Patient.builder()
                .firstName(request.getFirstName())
                .lastName(request.getLastName())
                .dateOfBirth(request.getDateOfBirth())
                .gender(request.getGender())
                .phone(request.getPhone())
                .email(request.getEmail())
                .address(request.getAddress())
                .nationality(request.getNationality())
                .occupation(request.getOccupation())
                .emergencyContact(request.getEmergencyContact())
                .contactPreference(request.getContactPreference() != null ?
                        request.getContactPreference() : Patient.ContactPreference.PHONE)
                .referralSource(request.getReferralSource())
                .mrn(generateMRN())
                .build();

        patient = patientRepository.save(patient);
        auditLogService.log("PATIENT_CREATE", "Patient", patient.getId().toString(), "Created new patient");

        return mapToResponseDto(patient);
    }

    @Transactional
    public PatientResponseDto updatePatient(UUID id, PatientRequestDto request) {
        Patient patient = fetchPatientOrThrow(id);



        // Update fields - only set if provided, so we don't overwrite with null
        if (request.getFirstName() != null) patient.setFirstName(request.getFirstName());
        if (request.getLastName() != null) patient.setLastName(request.getLastName());
        if (request.getDateOfBirth() != null) patient.setDateOfBirth(request.getDateOfBirth());
        if (request.getGender() != null) patient.setGender(request.getGender());
        if (request.getPhone() != null) patient.setPhone(request.getPhone());
        if (request.getEmail() != null) patient.setEmail(request.getEmail());
        if (request.getAddress() != null) patient.setAddress(request.getAddress());
        if (request.getNationality() != null) patient.setNationality(request.getNationality());
        if (request.getOccupation() != null) patient.setOccupation(request.getOccupation());
        if (request.getEmergencyContact() != null) patient.setEmergencyContact(request.getEmergencyContact());
        patient.setContactPreference(
                request.getContactPreference() != null
                        ? request.getContactPreference()
                        : Patient.ContactPreference.PHONE
        );
        if (request.getReferralSource() != null) patient.setReferralSource(request.getReferralSource());

        patient = patientRepository.save(patient);
        auditLogService.log("PATIENT_UPDATE", "Patient", patient.getId().toString(), "Updated patient details");

        return mapToResponseDto(patient);
    }

    @Transactional(readOnly = true)
    public PatientResponseDto getPatient(UUID id) {
        Patient patient = fetchPatientOrThrow(id);
        return mapToResponseDto(patient);
    }

    @Transactional(readOnly = true)
    public PagedResponse<PatientResponseDto> searchPatients(String keyword, LocalDate registeredFrom, LocalDate registeredTo, Pageable pageable) {
        Specification<Patient> spec = GenericSpecification.<Patient>notDeleted();

        if (keyword != null && !keyword.isBlank()) {
            Specification<Patient> keywordSpec = Specification.where(GenericSpecification.<Patient>contains("firstName", keyword))
                    .or(GenericSpecification.contains("lastName", keyword))
                    .or(GenericSpecification.contains("phone", keyword))
                    .or(GenericSpecification.contains("email", keyword))
                    .or(GenericSpecification.contains("mrn", keyword));
            spec = spec.and(keywordSpec);
        }

        if (registeredFrom != null || registeredTo != null) {
            // Convert LocalDate to LocalDateTime for createdAt comparison
            LocalDateTime from = registeredFrom != null ? registeredFrom.atStartOfDay() : null;
            LocalDateTime to = registeredTo != null ? registeredTo.atTime(23, 59, 59) : null;
            spec = spec.and(GenericSpecification.between("createdAt", from, to));
        }

        Page<Patient> page = patientRepository.findAll(spec, pageable);
        List<PatientResponseDto> content = page.getContent().stream()
                .map(this::mapToResponseDto)
                .collect(Collectors.toList());

        return new PagedResponse<>(content, page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages(), page.isLast());
    }

    @Transactional
    public void deletePatient(UUID id) {
        Patient patient = fetchPatientOrThrow(id);
        patient.softDelete();
        patientRepository.save(patient);
        auditLogService.log("PATIENT_DELETE", "Patient", patient.getId().toString(), "Soft deleted patient");
    }

    @Transactional
    public void restorePatient(UUID id) {
        Patient patient = patientRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Patient not found"));
        if (!patient.isDeleted()) {
            throw new BadRequestException("Patient is not deleted");
        }
        patient.restore();
        patientRepository.save(patient);
        auditLogService.log("PATIENT_RESTORE", "Patient", patient.getId().toString(), "Restored patient");
    }

    private Patient fetchPatientOrThrow(UUID id) {
        return patientRepository.findById(id)
                .filter(p -> !p.isDeleted())
                .orElseThrow(() -> new ResourceNotFoundException("Patient", "id", id));
    }

    private String generateMRN() {
        String year = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy"));
        String prefix = "MRN-" + year + "-";
        long count = patientRepository.countByMrnStartingWith(prefix);
        long next = count + 1;
        return prefix + String.format("%05d", next);
    }

    private PatientResponseDto mapToResponseDto(Patient patient) {
        LocalDate insuranceExpiry = insuranceRepository.findByPatientId(patient.getId())
                .map(Insurance::getExpirationDate)
                .orElse(null);

        // Find the next upcoming appointment for the patient
        LocalDateTime nextAppt = appointmentRepository.findByPatientIdOrderByStartTimeDesc(patient.getId()).stream()
                .filter(a -> a.getStartTime().isAfter(LocalDateTime.now()) && 
                        a.getStatus() != com.dentaflow.domain.appointment.Appointment.Status.CANCELLED)
                .min((a1, a2) -> a1.getStartTime().compareTo(a2.getStartTime()))
                .map(com.dentaflow.domain.appointment.Appointment::getStartTime)
                .orElse(null);

        return PatientResponseDto.fromEntity(patient, insuranceExpiry, nextAppt);
    }
}
