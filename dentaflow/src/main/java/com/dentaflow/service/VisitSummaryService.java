package com.dentaflow.service;

import com.dentaflow.audit.AuditLogService;
import com.dentaflow.domain.appointment.Appointment;
import com.dentaflow.domain.billing.Invoice;
import com.dentaflow.domain.billing.InvoiceItem;
import com.dentaflow.domain.clinical.ClinicalNote;

import com.dentaflow.domain.visit.VisitSummary;
import com.dentaflow.domain.user.User;
import com.dentaflow.dto.CreateVisitSummaryRequest;
import com.dentaflow.dto.VisitSummaryDto;
import com.dentaflow.exception.BadRequestException;
import com.dentaflow.exception.ResourceNotFoundException;
import com.dentaflow.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import com.lowagie.text.*;
import com.lowagie.text.pdf.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
@RequiredArgsConstructor
public class VisitSummaryService {

    private static final Logger log = LoggerFactory.getLogger(VisitSummaryService.class);

    private final VisitSummaryRepository summaryRepository;
    private final ClinicalNoteRepository clinicalNoteRepository;
    private final AppointmentRepository appointmentRepository;
    private final InvoiceRepository invoiceRepository;

    private final UserRepository userRepository;
    private final AuditLogService auditLogService;
    private final PatientCheckInRepository patientCheckInRepository;
    private final NotificationService notificationService;
    private final VisitSummaryPdfService visitSummaryPdfService;

    @Transactional
    public VisitSummaryDto autoGenerateSummary(UUID appointmentId, UUID generatedByUserId) {
        Appointment appointment = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Appointment", "id", appointmentId));

        // Check if summary already exists - if so, regenerate it with fresh data
        Optional<VisitSummary> existing = summaryRepository.findByAppointmentId(appointmentId);
        VisitSummary summary;
        boolean isUpdate = false;

        User generatedBy = null;
        if (generatedByUserId != null) {
            generatedBy = userRepository.findById(generatedByUserId).orElse(null);
        }

        String presentingComplaint = "";
        String examination = "";
        String diagnosisSummary = "";
        String followUp = "";
        String clinicalProcedures = "";
        String additionalNotes = "";

        Optional<ClinicalNote> note = clinicalNoteRepository.findByAppointmentId(appointmentId);
        if (note.isPresent()) {
            ClinicalNote cn = note.get();
            
            try {
                // Parse clinical notes into structured sections
                Map<String, String> parsed = parseSectionsInternal(cn.getNotesContent());
                
                // Use parsed sections directly - default to empty string if not found
                presentingComplaint = parsed.getOrDefault("presentingComplaint", "");
                examination = parsed.getOrDefault("examination", "");
                diagnosisSummary = parsed.getOrDefault("diagnosis", "");
                followUp = parsed.getOrDefault("treatmentPlan", "");
                clinicalProcedures = parsed.getOrDefault("treatment", "");
                additionalNotes = parsed.getOrDefault("additionalNotes", "");

                // If no headers were matched and all fields are empty, map the entire content to presenting complaint
                if (presentingComplaint.isEmpty() && examination.isEmpty() && diagnosisSummary.isEmpty() 
                    && followUp.isEmpty() && clinicalProcedures.isEmpty() && additionalNotes.isEmpty()) {
                    presentingComplaint = cn.getNotesContent() != null ? cn.getNotesContent().trim() : "";
                }
            } catch (Exception e) {
                log.error("Error parsing clinical notes for appointment {}: {}", appointmentId, e.getMessage());
                // If parsing fails, try to use raw content as presenting complaint only
                presentingComplaint = cn.getNotesContent() != null ? cn.getNotesContent().trim() : "";
                examination = "";
                diagnosisSummary = "";
                followUp = "";
                clinicalProcedures = "";
                additionalNotes = "";
            }
        } else {
            throw new BadRequestException("Cannot generate Visit Summary until the dentist has started treatment and saved clinical notes.");
        }

        // 2. Procedures (Recorded in clinical notes)
        // Removed placeholder text for procedures

        // 3. Get prescriptions - MODULE REMOVED
        String medInstructionsStr = "";

        // 4. Get invoice info
        BigDecimal totalCost = BigDecimal.ZERO;
        BigDecimal totalInsurance = BigDecimal.ZERO;
        BigDecimal totalCoPay = BigDecimal.ZERO;
        BigDecimal amountPaid = BigDecimal.ZERO;
        BigDecimal balanceDue = BigDecimal.ZERO;
        StringBuilder costBreakdown = new StringBuilder();
        List<Invoice> invoices = invoiceRepository.findAll().stream()
                .filter(inv -> inv.getAppointment() != null && inv.getAppointment().getId().equals(appointmentId))
                .collect(Collectors.toList());

        if (!invoices.isEmpty()) {
            Invoice invoice = invoices.get(0);
            totalCost = invoice.getGrandTotal();
            amountPaid = invoice.getGrandTotal().subtract(invoice.getBalanceDue());
            balanceDue = invoice.getBalanceDue();

             for (InvoiceItem ii : invoice.getItems()) {
                 costBreakdown.append(ii.getDescription())
                         .append(" x").append(ii.getQuantity())
                         .append(" = GH₵").append(ii.getTotalPrice()).append("\n");
             }
         } else {
             costBreakdown.append("");
         }

        if (existing.isPresent()) {
            // Regenerate existing summary with fresh data from clinical notes only if empty
            summary = existing.get();
            if (summary.getPresentingComplaint() == null || summary.getPresentingComplaint().trim().isEmpty()) {
                summary.setPresentingComplaint(presentingComplaint);
            }
            if (summary.getExamination() == null || summary.getExamination().trim().isEmpty()) {
                summary.setExamination(examination);
            }
            if (summary.getProceduresPerformed() == null || summary.getProceduresPerformed().trim().isEmpty()) {
                summary.setProceduresPerformed(clinicalProcedures);
            }
            if (summary.getDiagnosisSummary() == null || summary.getDiagnosisSummary().trim().isEmpty()) {
                summary.setDiagnosisSummary(diagnosisSummary);
            }
            if (summary.getFollowUpInstructions() == null || summary.getFollowUpInstructions().trim().isEmpty()) {
                summary.setFollowUpInstructions(followUp);
            }
            if (summary.getMedicationInstructions() == null || summary.getMedicationInstructions().trim().isEmpty()) {
                summary.setMedicationInstructions(medInstructionsStr);
            }
            if (summary.getAdditionalNotes() == null || summary.getAdditionalNotes().trim().isEmpty()) {
                summary.setAdditionalNotes(additionalNotes);
            }
            
            // Always update billing info
            summary.setCostBreakdown(costBreakdown.toString());
            summary.setTotalCharged(totalCost);
            summary.setInsuranceCovered(totalInsurance);
            summary.setPatientOwes(totalCoPay.compareTo(BigDecimal.ZERO) > 0 ? totalCoPay : totalCost.subtract(totalInsurance));
            summary.setAmountPaid(amountPaid);
            summary.setBalanceDue(balanceDue);
            isUpdate = true;
        } else {
            // Create new summary
            summary = VisitSummary.builder()
                    .appointment(appointment)
                    .patient(appointment.getPatient())
                    .generatedBy(generatedBy)
                    .presentingComplaint(presentingComplaint)
                    .examination(examination)
                    .proceduresPerformed(clinicalProcedures)
                    .diagnosisSummary(diagnosisSummary)
                    .followUpInstructions(followUp)
                    .medicationInstructions(medInstructionsStr)
                    .homeCareTips("")
                    .additionalNotes(additionalNotes)
                    .costBreakdown(costBreakdown.toString())
                    .totalCharged(totalCost)
                    .insuranceCovered(totalInsurance)
                    .patientOwes(totalCoPay.compareTo(BigDecimal.ZERO) > 0 ? totalCoPay : totalCost.subtract(totalInsurance))
                    .amountPaid(amountPaid)
                    .balanceDue(balanceDue)
                    .build();
        }

        summary = summaryRepository.save(summary);

        String action = isUpdate ? "REGENERATE" : "GENERATE";
        String message = isUpdate
                ? "Regenerated visit summary for appointment " + appointmentId + " after clinical note update"
                : "Auto-generated visit summary for appointment " + appointmentId;
        auditLogService.log("VISIT_SUMMARY_" + action, "VisitSummary", summary.getId().toString(), message);

        // ── Auto-completion hook: signal receptionist that the dentist is done ──
        // Only run auto-complete on initial generation, not on regeneration
        if (!isUpdate) {
            autoCompleteQueueAndNotify(appointment);
        }

        return VisitSummaryDto.fromEntity(summary);
    }

    private String extractSection(String content, String startHeader, String endHeader) {
        if (!content.contains(startHeader)) return "";
        int startIndex = content.indexOf(startHeader) + startHeader.length();
        int endIndex = endHeader != null && content.contains(endHeader) ? content.indexOf(endHeader) : content.length();
        if (startIndex > endIndex && endHeader != null) {
            endIndex = content.length();
        }
        return content.substring(startIndex, endIndex).trim();
    }

    private Map<String, String> parseSectionsInternal(String notesContent) {
        Map<String, String> out = new HashMap<>();
        if (notesContent == null || notesContent.trim().isEmpty()) return out;

        // Use specific header patterns in order of priority to avoid duplicates
        String[] headerPatterns = new String[] {
            "presenting complaint",
            "examination",
            "impression / diagnosis",
            "treatment plan",
            "treatment done",
            "additional notes"
        };

        String[] lines = notesContent.split("\\r?\\n");
        Map<Integer, String> positions = new java.util.TreeMap<>();
        
        for (int i = 0; i < lines.length; i++) {
            String l = lines[i].trim();
            String ll = l.toLowerCase();
            
            for (int h = 0; h < headerPatterns.length; h++) {
                String pattern = headerPatterns[h];
                // Match exact header or header followed by colon/dash
                if (ll.equals(pattern) || ll.startsWith(pattern + ":") || ll.startsWith(pattern + " -")) {
                    // Only add if this position hasn't been matched by a more specific pattern
                    if (!positions.containsKey(i)) {
                        positions.put(i, pattern);
                    }
                    break;
                }
            }
        }

        List<Integer> idxs = new java.util.ArrayList<>(positions.keySet());
        for (int p = 0; p < idxs.size(); p++) {
            int start = idxs.get(p);
            int end = (p + 1 < idxs.size()) ? idxs.get(p + 1) : lines.length;
            String header = positions.get(start);
            StringBuilder sb = new StringBuilder();
            for (int j = start + 1; j < end; j++) {
                sb.append(lines[j]).append("\n");
            }
            String extracted = sb.toString().replaceAll("<[^>]*>", "").trim();
            // Skip empty sections instead of adding placeholder
            if (extracted.isEmpty()) continue;
            switch (header) {
                case "presenting complaint":
                    out.put("presentingComplaint", extracted);
                    break;
                case "examination":
                    out.put("examination", extracted);
                    break;
                case "impression / diagnosis":
                    out.put("diagnosis", extracted);
                    break;
                case "treatment plan":
                    out.put("treatmentPlan", extracted);
                    break;
                case "treatment done":
                    out.put("treatment", extracted);
                    break;
                case "additional notes":
                    out.put("additionalNotes", extracted);
                    break;
            }
        }

        return out;
    }

    @Transactional
    public VisitSummaryDto updateSummary(UUID summaryId, CreateVisitSummaryRequest request) {
        VisitSummary summary = summaryRepository.findById(summaryId)
                .orElseThrow(() -> new ResourceNotFoundException("VisitSummary", "id", summaryId));

        if (summary.isSignedByDentist()) {
            throw new BadRequestException("Cannot edit a signed visit summary");
        }

        if (request.getProceduresPerformed() != null) summary.setProceduresPerformed(request.getProceduresPerformed());
        if (request.getExamination() != null) summary.setExamination(request.getExamination());
        if (request.getDiagnosisSummary() != null) summary.setDiagnosisSummary(request.getDiagnosisSummary());
        if (request.getFollowUpInstructions() != null) summary.setFollowUpInstructions(request.getFollowUpInstructions());
        if (request.getMedicationInstructions() != null) summary.setMedicationInstructions(request.getMedicationInstructions());
        if (request.getNextAppointmentDate() != null) summary.setNextAppointmentDate(request.getNextAppointmentDate());
        if (request.getNextAppointmentReason() != null) summary.setNextAppointmentReason(request.getNextAppointmentReason());
        if (request.getHomeCareTips() != null) summary.setHomeCareTips(request.getHomeCareTips());
        if (request.getAdditionalNotes() != null) summary.setAdditionalNotes(request.getAdditionalNotes());
        if (request.getTotalCharged() != null) summary.setTotalCharged(request.getTotalCharged());
        if (request.getInsuranceCovered() != null) summary.setInsuranceCovered(request.getInsuranceCovered());
        if (request.getPatientOwes() != null) summary.setPatientOwes(request.getPatientOwes());
        if (request.getAmountPaid() != null) summary.setAmountPaid(request.getAmountPaid());
        if (request.getBalanceDue() != null) summary.setBalanceDue(request.getBalanceDue());

        summary = summaryRepository.save(summary);

        auditLogService.log("VISIT_SUMMARY_UPDATE", "VisitSummary", summaryId.toString(), "Updated visit summary");

        return VisitSummaryDto.fromEntity(summary);
    }

    @Transactional
    public VisitSummaryDto signSummary(UUID summaryId) {
        VisitSummary summary = summaryRepository.findById(summaryId)
                .orElseThrow(() -> new ResourceNotFoundException("VisitSummary", "id", summaryId));

        summary.setSignedByDentist(true);
        summary.setDentistSignatureTimestamp(LocalDateTime.now());
        summary = summaryRepository.save(summary);

        auditLogService.log("VISIT_SUMMARY_SIGN", "VisitSummary", summaryId.toString(), "Dentist signed visit summary");

        return VisitSummaryDto.fromEntity(summary);
    }

    @Transactional(readOnly = true)
    public VisitSummaryDto getByAppointment(UUID appointmentId) {
        return summaryRepository.findByAppointmentId(appointmentId)
                .map(VisitSummaryDto::fromEntity)
                .orElse(null);
    }

    @Transactional(readOnly = true)
    public List<VisitSummaryDto> getByPatient(UUID patientId) {
        return summaryRepository.findByPatient_IdOrderByCreatedAtDesc(patientId).stream()
                .map(VisitSummaryDto::fromEntity)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public byte[] generatePdf(UUID id) {
        return visitSummaryPdfService.generatePdf(id.toString());
    }

    private void autoCompleteQueueAndNotify(Appointment appointment) {
        try {
            patientCheckInRepository.findByAppointmentId(appointment.getId()).ifPresent(checkIn -> {
                if (checkIn.getStatus() != com.dentaflow.domain.queue.PatientCheckIn.Status.COMPLETED &&
                    checkIn.getStatus() != com.dentaflow.domain.queue.PatientCheckIn.Status.NO_SHOW) {
                    checkIn.setStatus(com.dentaflow.domain.queue.PatientCheckIn.Status.COMPLETED);
                    checkIn.setCompletedTime(LocalDateTime.now());
                    if (checkIn.getSeenTime() == null) checkIn.setSeenTime(LocalDateTime.now());
                    if (checkIn.getCalledTime() == null) checkIn.setCalledTime(LocalDateTime.now());
                    patientCheckInRepository.save(checkIn);
                    log.info("Auto-completed treatment check-in {} via visit summary auto-generation", checkIn.getId());
                    
                    // Notify receptionists
                    notificationService.sendToReceptionists(
                            "Treatment Ended - Visit Summary Ready",
                            appointment.getPatient().getFullName() + " has completed treatment and visit summary is ready. Ready for checkout/billing.",
                            com.dentaflow.domain.notification.Notification.Type.QUEUE_UPDATE,
                            "/waiting-room.html"
                    );
                }
            });
        } catch (Exception e) {
            log.warn("Failed to auto-complete queue entry on visit summary generation: {}", e.getMessage());
        }
    }
}