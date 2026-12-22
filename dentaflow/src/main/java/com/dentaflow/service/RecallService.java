package com.dentaflow.service;

import com.dentaflow.audit.AuditLogService;
import com.dentaflow.domain.appointment.Appointment;
import com.dentaflow.domain.patient.Patient;
import com.dentaflow.exception.ResourceNotFoundException;
import com.dentaflow.repository.PatientRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Recall list: patients who have not been seen for a while and have nothing booked,
 * so the front desk can call / WhatsApp them for a check-up.
 */
@Service
@RequiredArgsConstructor
public class RecallService {

    private final EntityManager entityManager;
    private final PatientRepository patientRepository;
    private final AuditLogService auditLogService;

    public record RecallDto(UUID patientId, String patientName, String mrn, String phone, LocalDateTime lastVisit,
                            long monthsSinceVisit, String lastReason, LocalDateTime lastReminderAt) {
    }

    @Transactional(readOnly = true)
    public List<RecallDto> getDueRecalls(int months, String search) {
        int safeMonths = Math.max(1, Math.min(months, 60));
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime cutoff = now.minusMonths(safeMonths);

        // Last completed visit per patient
        List<Object[]> lastVisits = entityManager.createQuery(
                        "SELECT a.patient.id, MAX(a.startTime) FROM Appointment a " +
                                "WHERE a.status = :completed AND a.deletedAt IS NULL " +
                                "GROUP BY a.patient.id HAVING MAX(a.startTime) < :cutoff", Object[].class)
                .setParameter("completed", Appointment.Status.COMPLETED)
                .setParameter("cutoff", cutoff)
                .getResultList();
        if (lastVisits.isEmpty()) return List.of();

        // Patients who already have something booked in the future are not due
        Set<UUID> booked = new HashSet<>(entityManager.createQuery(
                        "SELECT DISTINCT a.patient.id FROM Appointment a WHERE a.startTime > :now " +
                                "AND a.deletedAt IS NULL AND a.status IN :active", UUID.class)
                .setParameter("now", now)
                .setParameter("active", List.of(Appointment.Status.SCHEDULED, Appointment.Status.CONFIRMED,
                        Appointment.Status.WAITING, Appointment.Status.IN_TREATMENT))
                .getResultList());

        Map<UUID, LocalDateTime> lastVisitByPatient = new HashMap<>();
        for (Object[] row : lastVisits) {
            UUID pid = (UUID) row[0];
            if (!booked.contains(pid)) lastVisitByPatient.put(pid, (LocalDateTime) row[1]);
        }
        if (lastVisitByPatient.isEmpty()) return List.of();

        String term = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        List<RecallDto> result = new ArrayList<>();
        for (Patient p : patientRepository.findAllById(lastVisitByPatient.keySet())) {
            if (p.isDeleted()) continue;
            if (!term.isEmpty()) {
                String hay = (p.getFullName() + " " + p.getPhone() + " " + p.getMrn()).toLowerCase(Locale.ROOT);
                if (!hay.contains(term)) continue;
            }
            LocalDateTime last = lastVisitByPatient.get(p.getId());
            result.add(new RecallDto(p.getId(), p.getFullName(), p.getMrn(), p.getPhone(), last,
                    ChronoUnit.MONTHS.between(last, now), lastReason(p.getId(), last), p.getLastRecallReminderAt()));
        }
        // Longest overdue first
        result.sort(Comparator.comparing(RecallDto::lastVisit));
        return result;
    }

    @Transactional(readOnly = true)
    public long countDue(int months) {
        return getDueRecalls(months, null).size();
    }

    @Transactional
    public void markReminded(UUID patientId) {
        Patient patient = patientRepository.findById(patientId)
                .filter(p -> !p.isDeleted())
                .orElseThrow(() -> new ResourceNotFoundException("Patient", "id", patientId));
        patient.setLastRecallReminderAt(LocalDateTime.now());
        patientRepository.save(patient);
        auditLogService.log("RECALL_REMINDER", "Patient", patientId.toString(), "Recall reminder sent");
    }

    private String lastReason(UUID patientId, LocalDateTime when) {
        List<String> reasons = entityManager.createQuery(
                        "SELECT a.reason FROM Appointment a WHERE a.patient.id = :pid AND a.startTime = :when", String.class)
                .setParameter("pid", patientId)
                .setParameter("when", when)
                .setMaxResults(1)
                .getResultList();
        return reasons.isEmpty() ? null : reasons.get(0);
    }
}
