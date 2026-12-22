package com.dentaflow.service;

import com.dentaflow.audit.AuditLogService;
import com.dentaflow.domain.clinical.DentalChartEntry;
import com.dentaflow.domain.patient.Patient;
import com.dentaflow.exception.BadRequestException;
import com.dentaflow.exception.ResourceNotFoundException;
import com.dentaflow.repository.DentalChartEntryRepository;
import com.dentaflow.repository.PatientRepository;
import com.dentaflow.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Odontogram (tooth chart) management.
 */
@Service
@RequiredArgsConstructor
public class DentalChartService {

    /** FDI permanent (11-18, 21-28, 31-38, 41-48) and primary (51-55, 61-65, 71-75, 81-85) teeth. */
    private static final Pattern FDI_TOOTH = Pattern.compile("^([1-4][1-8]|[5-8][1-5])$");
    private static final Pattern SURFACES = Pattern.compile("^[MODBLFI]{0,5}$");

    private final DentalChartEntryRepository chartRepository;
    private final PatientRepository patientRepository;
    private final AuditLogService auditLogService;

    public record ChartEntryRequest(String toothNumber, String surfaces, String condition, String notes) {
    }

    public record ChartEntryDto(UUID id, String toothNumber, String surfaces, String condition, String notes,
                                String recordedByName, LocalDateTime recordedAt, LocalDateTime resolvedAt) {
        static ChartEntryDto from(DentalChartEntry e) {
            return new ChartEntryDto(e.getId(), e.getToothNumber(), e.getSurfaces(), e.getCondition().name(),
                    e.getNotes(), e.getRecordedByName(), e.getCreatedAt(), e.getDeletedAt());
        }
    }

    @Transactional(readOnly = true)
    public List<ChartEntryDto> getChart(UUID patientId, boolean includeHistory) {
        fetchPatient(patientId);
        List<DentalChartEntry> entries = includeHistory
                ? chartRepository.findByPatientIdOrderByCreatedAtDesc(patientId)
                : chartRepository.findByPatientIdAndDeletedAtIsNullOrderByCreatedAtDesc(patientId);
        return entries.stream().map(ChartEntryDto::from).toList();
    }

    @Transactional
    public List<ChartEntryDto> addEntries(UUID patientId, List<ChartEntryRequest> requests) {
        Patient patient = fetchPatient(patientId);
        if (requests == null || requests.isEmpty()) {
            throw new BadRequestException("At least one tooth finding is required.");
        }
        String recordedBy = CurrentUser.displayName();
        List<DentalChartEntry> saved = requests.stream().map(r -> {
            String tooth = r.toothNumber() == null ? "" : r.toothNumber().trim();
            if (!FDI_TOOTH.matcher(tooth).matches()) {
                throw new BadRequestException("Invalid tooth number: " + tooth);
            }
            DentalChartEntry.Condition condition;
            try {
                condition = DentalChartEntry.Condition.valueOf(String.valueOf(r.condition()).toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                throw new BadRequestException("Invalid tooth condition: " + r.condition());
            }
            String surfaces = r.surfaces() == null ? null : r.surfaces().trim().toUpperCase(Locale.ROOT);
            if (surfaces != null && !SURFACES.matcher(surfaces).matches()) {
                throw new BadRequestException("Invalid surfaces: " + surfaces);
            }
            return DentalChartEntry.builder()
                    .patient(patient)
                    .toothNumber(tooth)
                    .surfaces(surfaces == null || surfaces.isEmpty() ? null : surfaces)
                    .condition(condition)
                    .notes(r.notes())
                    .recordedByName(recordedBy)
                    .build();
        }).toList();

        List<DentalChartEntry> result = chartRepository.saveAll(saved);
        auditLogService.log("DENTAL_CHART_UPDATE", "Patient", patientId.toString(),
                "Recorded " + result.size() + " tooth finding(s)");
        return result.stream().map(ChartEntryDto::from).toList();
    }

    @Transactional
    public void resolveEntry(UUID patientId, UUID entryId) {
        DentalChartEntry entry = chartRepository.findById(entryId)
                .filter(e -> e.getPatient().getId().equals(patientId))
                .orElseThrow(() -> new ResourceNotFoundException("Chart entry", "id", entryId));
        if (!entry.isDeleted()) {
            entry.softDelete();
            chartRepository.save(entry);
            auditLogService.log("DENTAL_CHART_UPDATE", "Patient", patientId.toString(),
                    "Resolved " + entry.getCondition() + " on tooth " + entry.getToothNumber());
        }
    }

    private Patient fetchPatient(UUID patientId) {
        return patientRepository.findById(patientId)
                .filter(p -> !p.isDeleted())
                .orElseThrow(() -> new ResourceNotFoundException("Patient", "id", patientId));
    }
}
