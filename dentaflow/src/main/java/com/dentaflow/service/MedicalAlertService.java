package com.dentaflow.service;

import com.dentaflow.audit.AuditLogService;
import com.dentaflow.domain.patient.MedicalHistory;
import com.dentaflow.domain.patient.Patient;
import com.dentaflow.exception.ResourceNotFoundException;
import com.dentaflow.repository.MedicalHistoryRepository;
import com.dentaflow.repository.PatientRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

/**
 * Patient medical alerts: allergies, chronic conditions, medications and quick risk flags
 * that every clinician should see before treating the patient.
 */
@Service
@RequiredArgsConstructor
public class MedicalAlertService {

    /** Conditions commonly screened for in dental practice. */
    public static final List<String> KNOWN_FLAGS = List.of(
            "HYPERTENSION", "DIABETES", "ASTHMA", "SICKLE_CELL", "HEART_DISEASE", "BLEEDING_DISORDER",
            "ON_BLOOD_THINNERS", "PREGNANT", "HEPATITIS", "HIV", "EPILEPSY", "KIDNEY_DISEASE");

    private final MedicalHistoryRepository medicalHistoryRepository;
    private final PatientRepository patientRepository;
    private final AuditLogService auditLogService;

    public record MedicalAlertDto(String allergies, String underlyingConditions, String currentMedications,
                                  List<String> flags, String bloodGroup, boolean hasAlerts,
                                  String updatedBy, LocalDateTime updatedAt, List<String> availableFlags) {
    }

    public record MedicalAlertRequest(String allergies, String underlyingConditions, String currentMedications,
                                      List<String> flags, String bloodGroup) {
    }

    @Transactional(readOnly = true)
    public MedicalAlertDto get(UUID patientId) {
        fetchPatient(patientId);
        return medicalHistoryRepository.findByPatientId(patientId)
                .filter(mh -> !mh.isDeleted())
                .map(this::toDto)
                .orElseGet(() -> new MedicalAlertDto(null, null, null, List.of(), null, false, null, null, KNOWN_FLAGS));
    }

    @Transactional
    public MedicalAlertDto save(UUID patientId, MedicalAlertRequest request) {
        Patient patient = fetchPatient(patientId);
        MedicalHistory mh = medicalHistoryRepository.findByPatientId(patientId)
                .orElseGet(() -> MedicalHistory.builder().patient(patient).build());
        if (mh.isDeleted()) mh.restore();

        mh.setAllergies(clean(request.allergies()));
        mh.setUnderlyingConditions(clean(request.underlyingConditions()));
        mh.setCurrentMedications(clean(request.currentMedications()));
        mh.setBloodGroup(clean(request.bloodGroup()));

        List<String> flags = request.flags() == null ? List.of() : request.flags().stream()
                .filter(Objects::nonNull)
                .map(f -> f.trim().toUpperCase(Locale.ROOT))
                .filter(KNOWN_FLAGS::contains)
                .distinct()
                .toList();
        mh.setConditionFlags(flags.isEmpty() ? null : String.join(",", flags));

        mh = medicalHistoryRepository.save(mh);
        auditLogService.log("MEDICAL_ALERT_UPDATE", "Patient", patientId.toString(), "Updated medical alerts");
        return toDto(mh);
    }

    private MedicalAlertDto toDto(MedicalHistory mh) {
        List<String> flags = mh.getConditionFlags() == null || mh.getConditionFlags().isBlank()
                ? List.of()
                : Arrays.stream(mh.getConditionFlags().split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
        boolean hasAlerts = notBlank(mh.getAllergies()) || notBlank(mh.getUnderlyingConditions()) || !flags.isEmpty();
        return new MedicalAlertDto(mh.getAllergies(), mh.getUnderlyingConditions(), mh.getCurrentMedications(),
                flags, mh.getBloodGroup(), hasAlerts, mh.getUpdatedBy(),
                mh.getUpdatedAt() != null ? mh.getUpdatedAt() : mh.getCreatedAt(), KNOWN_FLAGS);
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    private static String clean(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private Patient fetchPatient(UUID patientId) {
        return patientRepository.findById(patientId)
                .filter(p -> !p.isDeleted())
                .orElseThrow(() -> new ResourceNotFoundException("Patient", "id", patientId));
    }
}
