package com.dentaflow.service;

import com.dentaflow.domain.appointment.Appointment;
import com.dentaflow.domain.clinical.ClinicalNote;
import com.dentaflow.domain.clinical.ClinicalNoteEditHistory;
import com.dentaflow.domain.queue.PatientCheckIn;
import com.dentaflow.dto.AppointmentResponseDto;
import com.dentaflow.dto.ClinicalNoteDto;
import com.dentaflow.dto.ClinicalNoteRequestDto;
import com.dentaflow.dto.PagedResponse;
import com.dentaflow.exception.BadRequestException;
import com.dentaflow.exception.ResourceNotFoundException;
import com.dentaflow.repository.AppointmentRepository;
import com.dentaflow.repository.ClinicalNoteRepository;
import com.dentaflow.repository.ClinicalNoteEditHistoryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

@Service
@RequiredArgsConstructor
@Slf4j
public class ClinicalNoteService {

    private final ClinicalNoteRepository clinicalNoteRepository;
    private final AppointmentRepository appointmentRepository;
    private final NotificationService notificationService;
    private final org.springframework.messaging.simp.SimpMessagingTemplate messagingTemplate;
    private final com.dentaflow.repository.PatientCheckInRepository checkInRepository;
    private final ClinicalNoteEditHistoryRepository editHistoryRepository;

    @Transactional(readOnly = true)
    public PagedResponse<ClinicalNoteDto> getPagedNotes(String keyword, LocalDate dateFrom, LocalDate dateTo, Pageable pageable) {
        Page<ClinicalNote> notePage;
        if ((keyword != null && !keyword.trim().isEmpty()) || dateFrom != null || dateTo != null) {
            notePage = clinicalNoteRepository.searchByKeywordAndDateRange(keyword, dateFrom, dateTo, pageable);
        } else {
            notePage = clinicalNoteRepository.findAll(pageable);
        }

        List<ClinicalNoteDto> content = notePage.getContent().stream()
                .map(ClinicalNoteDto::fromEntity)
                .collect(Collectors.toList());

        return PagedResponse.<ClinicalNoteDto>builder()
                .content(content)
                .page(notePage.getNumber())
                .size(notePage.getSize())
                .totalElements(notePage.getTotalElements())
                .totalPages(notePage.getTotalPages())
                .last(notePage.isLast())
                .build();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getStats() {
        Map<String, Object> stats = new HashMap<>();
        long totalNotes = clinicalNoteRepository.count();
        long thisMonth = clinicalNoteRepository.countByCreatedAtAfter(LocalDateTime.now().minusDays(30));
        long withAttachments = clinicalNoteRepository.countByAttachmentsNotEmpty();
        long pendingNotes = appointmentRepository.countAppointmentsWithoutNotes();

        stats.put("totalNotes", totalNotes);
        stats.put("thisMonth", thisMonth);
        stats.put("withAttachments", withAttachments);
        stats.put("pendingNotes", pendingNotes);
        return stats;
    }

    @Transactional(readOnly = true)
    public List<AppointmentResponseDto> getAppointmentsWithoutNote() {
        List<Appointment> appointments = appointmentRepository.findAppointmentsWithoutNotes();
        return appointments.stream()
                .map(AppointmentResponseDto::fromEntity)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<ClinicalNoteDto> getNotesByPatientId(String patientId) {
        try {
            UUID patientUuid = UUID.fromString(patientId);
            List<ClinicalNote> notes = clinicalNoteRepository.findByPatientId(patientUuid);
            return notes.stream()
                    .map(ClinicalNoteDto::fromEntity)
                    .collect(Collectors.toList());
        } catch (IllegalArgumentException e) {
            throw new ResourceNotFoundException("Patient", "id", patientId);
        }
    }

    @Transactional
    public ClinicalNoteDto createNote(ClinicalNoteRequestDto request) {
        Appointment appointment = appointmentRepository.findById(request.getAppointmentId())
                .orElseThrow(() -> new ResourceNotFoundException("Appointment", "id", request.getAppointmentId()));

        // Validate that treatment has started for this appointment
        validateTreatmentStarted(appointment);

        ClinicalNote.ClinicalNoteBuilder noteBuilder = ClinicalNote.builder()
            .appointment(appointment)
            .notesContent(request.getNotesContent());

        Map<String, String> sections = parseSections(request.getNotesContent());
        noteBuilder.presentingComplaint(sections.getOrDefault("presentingComplaint", null));
        noteBuilder.examination(sections.getOrDefault("examination", null));
        noteBuilder.diagnosis(sections.getOrDefault("diagnosis", null));
        noteBuilder.treatmentPlanText(sections.getOrDefault("treatmentPlan", null));
        noteBuilder.treatmentText(sections.getOrDefault("treatment", null));

        ClinicalNote note = noteBuilder.build();

        note = clinicalNoteRepository.save(note);

        if (appointment.getStatus() != Appointment.Status.CANCELLED
                && appointment.getStatus() != Appointment.Status.NO_SHOW
                && appointment.getStatus() != Appointment.Status.COMPLETED) {
            appointment.setStatus(Appointment.Status.COMPLETED);
            appointmentRepository.save(appointment);
        }

        // Auto-complete any associated queue entry regardless of appointment status
        try {
            checkInRepository.findByAppointmentId(appointment.getId())
                .ifPresent(checkIn -> {
                    if (checkIn.getStatus() != com.dentaflow.domain.queue.PatientCheckIn.Status.COMPLETED
                            && checkIn.getStatus() != com.dentaflow.domain.queue.PatientCheckIn.Status.NO_SHOW) {
                        checkIn.setStatus(com.dentaflow.domain.queue.PatientCheckIn.Status.COMPLETED);
                        checkIn.setCompletedTime(java.time.LocalDateTime.now());
                        if (checkIn.getSeenTime() == null) {
                            checkIn.setSeenTime(java.time.LocalDateTime.now());
                        }
                        checkInRepository.save(checkIn);
                        messagingTemplate.convertAndSend("/topic/queue", "UPDATE");
                        log.info("Auto-completed queue entry for appointment {} via clinical note save", appointment.getId());
                        
                        // Notify receptionists that patient is ready for checkout/billing and next patient can be called
                        try {
                            notificationService.sendToReceptionists(
                                    "Treatment Ended - Next Patient Ready",
                                    appointment.getPatient().getFullName() + " has completed treatment and clinical notes have been saved. Next patient in queue can now be called.",
                                    com.dentaflow.domain.notification.Notification.Type.QUEUE_UPDATE,
                                    "/waiting-room.html"
                            );
                            notificationService.sendToReceptionists(
                                    "Patient Ready for Checkout",
                                    appointment.getPatient().getFullName() + "'s visit is complete. Please proceed with billing.",
                                    com.dentaflow.domain.notification.Notification.Type.PAYMENT_DUE,
                                    "/billing.html"
                            );
                            messagingTemplate.convertAndSend("/topic/invoices", "READY_TO_BILL");
                            messagingTemplate.convertAndSend("/topic/queue", "UPDATE");
                        } catch (Exception e) {
                            log.warn("Failed to send checkout notification: {}", e.getMessage());
                        }
                    }
                });
        } catch (Exception e) {
            log.warn("Failed to auto-complete queue entry: {}", e.getMessage());
        }

        return ClinicalNoteDto.fromEntity(note);
    }

    @Transactional
    public ClinicalNoteDto updateNote(UUID noteId, ClinicalNoteRequestDto request) {
        ClinicalNote note = clinicalNoteRepository.findById(noteId)
                .orElseThrow(() -> new ResourceNotFoundException("ClinicalNote", "id", noteId));

        // Validate that treatment has started for this appointment
        validateTreatmentStarted(note.getAppointment());

        // Store the previous content for edit history tracking (HEFRA compliance)
        String previousContent = note.getNotesContent();

        note.setNotesContent(request.getNotesContent());

        Map<String, String> sections = parseSections(request.getNotesContent());
        note.setPresentingComplaint(sections.getOrDefault("presentingComplaint", null));
        note.setExamination(sections.getOrDefault("examination", null));
        note.setDiagnosis(sections.getOrDefault("diagnosis", null));
        note.setTreatmentPlanText(sections.getOrDefault("treatmentPlan", null));
        note.setTreatmentText(sections.getOrDefault("treatment", null));

        note = clinicalNoteRepository.save(note);

        // Record edit history for HEFRA compliance
        String currentUser = getCurrentUsername();
        ClinicalNoteEditHistory editHistory = ClinicalNoteEditHistory.builder()
                .clinicalNote(note)
                .editedBy(currentUser)
                .editedAt(LocalDateTime.now())
                .previousContent(previousContent)
                .newContent(request.getNotesContent())
                .editReason("Clinical note updated")
                .build();
        editHistoryRepository.save(editHistory);

        log.info("Clinical note {} edited by {}", noteId, currentUser);

        return ClinicalNoteDto.fromEntity(note);
    }

    // Very small heuristic parser to extract common sections from clinical notes.
    private Map<String, String> parseSections(String notesContent) {
        Map<String, String> out = new HashMap<>();
        if (notesContent == null || notesContent.trim().isEmpty()) return out;

        String[] headers = new String[] {"presenting complaint", "examination", "impression / diagnosis", "impression", "diagnosis", "treatment plan", "treatment", "treatment done"};

        String lower = notesContent.toLowerCase();
        // Find positions of headers
        Map<Integer, String> positions = new java.util.TreeMap<>();
        String[] lines = notesContent.split("\\r?\\n");
        for (int i = 0; i < lines.length; i++) {
            String l = lines[i].trim();
            String ll = l.toLowerCase();
            for (String h : headers) {
                // header may be present with or without colon
                if (ll.startsWith(h) || ll.matches("^" + java.util.regex.Pattern.quote(h) + "\\\s*[:\\-].*$")) {
                    positions.put(i, h);
                    break;
                }
            }
        }

        if (positions.isEmpty()) {
            return out;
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
            if (extracted.isEmpty()) continue;
            switch (header) {
                case "presenting complaint":
                    out.put("presentingComplaint", extracted);
                    break;
                case "examination":
                    out.put("examination", extracted);
                    break;
                case "impression / diagnosis":
                case "impression":
                case "diagnosis":
                    out.put("diagnosis", extracted);
                    break;
                case "treatment plan":
                    out.put("treatmentPlan", extracted);
                    break;
                case "treatment":
                case "treatment done":
                    out.put("treatment", extracted);
                    break;
            }
        }

        return out;
    }

    @Transactional
    public void deleteNote(UUID noteId) {
        ClinicalNote note = clinicalNoteRepository.findById(noteId)
                .orElseThrow(() -> new ResourceNotFoundException("ClinicalNote", "id", noteId));
        
        note.softDelete();
        clinicalNoteRepository.save(note);
    }

    /**
     * Validates that treatment has started for the given appointment.
     * Checks if the patient is in IN_PROGRESS status in the queue.
     * If not, throws a BadRequestException.
     */
    private void validateTreatmentStarted(Appointment appointment) {
        if (appointment == null) {
            throw new BadRequestException("Appointment is required to save clinical notes");
        }

        // Check if there's a check-in entry for this appointment
        PatientCheckIn checkIn = checkInRepository.findByAppointmentId(appointment.getId())
                .orElse(null);

        if (checkIn == null) {
            throw new BadRequestException("Patient has not checked in. Please check in the patient first.");
        }

        // Only allow clinical notes if treatment has started (IN_PROGRESS) or completed
        if (checkIn.getStatus() != PatientCheckIn.Status.IN_PROGRESS
                && checkIn.getStatus() != PatientCheckIn.Status.COMPLETED) {
            throw new BadRequestException(
                "Please click 'Start Treatment' first before saving clinical notes. " +
                "Current status: " + checkIn.getStatus().name().replace("_", " ")
            );
        }
    }

    /**
     * Gets the current logged-in username from Spring Security context.
     */
    private String getCurrentUsername() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getPrincipal())) {
            return auth.getName();
        }
        return "SYSTEM";
    }

    /**
     * Retrieves edit history for a clinical note (HEFRA compliance).
     */
    @Transactional(readOnly = true)
    public List<com.dentaflow.dto.ClinicalNoteEditHistoryDto> getEditHistory(UUID noteId) {
        ClinicalNote note = clinicalNoteRepository.findById(noteId)
                .orElseThrow(() -> new ResourceNotFoundException("ClinicalNote", "id", noteId));

        return editHistoryRepository.findByClinicalNoteIdOrderByEditedAtDesc(noteId).stream()
                .map(history -> com.dentaflow.dto.ClinicalNoteEditHistoryDto.builder()
                        .id(history.getId())
                        .clinicalNoteId(history.getClinicalNote().getId())
                        .editedBy(history.getEditedBy())
                        .editedAt(history.getEditedAt())
                        .previousContent(history.getPreviousContent())
                        .newContent(history.getNewContent())
                        .editReason(history.getEditReason())
                        .editSummary("Edited by " + history.getEditedBy() + " on " +
                                history.getEditedAt().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")))
                        .build())
                .collect(Collectors.toList());
    }

    /**
     * Generates a PDF of a clinical note (including edit history for audit purposes).
     */
    @Transactional(readOnly = true)
    public byte[] generateClinicalNotePdf(ClinicalNote note) {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            com.lowagie.text.Document doc = new com.lowagie.text.Document();
            com.lowagie.text.pdf.PdfWriter.getInstance(doc, baos);
            doc.open();

            // Colors
            java.awt.Color BRAND = new java.awt.Color(37, 99, 235);
            java.awt.Color DARK = new java.awt.Color(30, 41, 59);
            java.awt.Color MUTED = new java.awt.Color(100, 116, 139);
            java.awt.Color LIGHT_BG = new java.awt.Color(248, 250, 252);
            java.awt.Color BORDER_COLOR = new java.awt.Color(226, 232, 240);

            // Fonts
            com.lowagie.text.Font titleFont = com.lowagie.text.FontFactory.getFont(com.lowagie.text.FontFactory.HELVETICA_BOLD, 18, BRAND);
            com.lowagie.text.Font docTypeFont = com.lowagie.text.FontFactory.getFont(com.lowagie.text.FontFactory.HELVETICA_BOLD, 13, MUTED);
            com.lowagie.text.Font sectionTitleFont = com.lowagie.text.FontFactory.getFont(com.lowagie.text.FontFactory.HELVETICA_BOLD, 11, BRAND);
            com.lowagie.text.Font labelFont = com.lowagie.text.FontFactory.getFont(com.lowagie.text.FontFactory.HELVETICA_BOLD, 9, MUTED);
            com.lowagie.text.Font valueFont = com.lowagie.text.FontFactory.getFont(com.lowagie.text.FontFactory.HELVETICA_BOLD, 10, DARK);
            com.lowagie.text.Font bodyFont = com.lowagie.text.FontFactory.getFont(com.lowagie.text.FontFactory.HELVETICA, 10, DARK);
            com.lowagie.text.Font auditFont = com.lowagie.text.FontFactory.getFont(com.lowagie.text.FontFactory.HELVETICA, 8, DARK);
            com.lowagie.text.Font auditLabelFont = com.lowagie.text.FontFactory.getFont(com.lowagie.text.FontFactory.HELVETICA_BOLD, 8, MUTED);

            java.time.format.DateTimeFormatter df = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

            // --- HEADER SECTION ---
            com.lowagie.text.pdf.PdfPTable headerTable = new com.lowagie.text.pdf.PdfPTable(2);
            headerTable.setWidthPercentage(100);
            headerTable.setWidths(new float[]{3f, 1f});

            com.lowagie.text.pdf.PdfPCell clinicCell = new com.lowagie.text.pdf.PdfPCell();
            clinicCell.setBorder(com.lowagie.text.Rectangle.NO_BORDER);
            clinicCell.addElement(new com.lowagie.text.Paragraph("Michigan Dental Clinic", titleFont));
            clinicCell.addElement(new com.lowagie.text.Paragraph("Pantang-Abokobi Borla Road | Paraku Junction", labelFont));
            clinicCell.addElement(new com.lowagie.text.Paragraph("GE-032-0888 | Phone: 0242789512", labelFont));
            headerTable.addCell(clinicCell);

            // Add clinic logo if exists
            try (java.io.InputStream logoStream = getClass().getClassLoader().getResourceAsStream("static/components/michigan logo.png")) {
                if (logoStream != null) {
                    byte[] logoBytes = logoStream.readAllBytes();
                    com.lowagie.text.Image logo = com.lowagie.text.Image.getInstance(logoBytes);
                    logo.scaleToFit(70f, 70f);
                    com.lowagie.text.pdf.PdfPCell logoCell = new com.lowagie.text.pdf.PdfPCell(logo);
                    logoCell.setBorder(com.lowagie.text.Rectangle.NO_BORDER);
                    logoCell.setHorizontalAlignment(com.lowagie.text.Element.ALIGN_RIGHT);
                    headerTable.addCell(logoCell);
                } else {
                    com.lowagie.text.pdf.PdfPCell rightCell = new com.lowagie.text.pdf.PdfPCell();
                    rightCell.setBorder(com.lowagie.text.Rectangle.NO_BORDER);
                    com.lowagie.text.Paragraph pLabel = new com.lowagie.text.Paragraph("CLINICAL NOTE", docTypeFont);
                    pLabel.setAlignment(com.lowagie.text.Element.ALIGN_RIGHT);
                    rightCell.addElement(pLabel);
                    headerTable.addCell(rightCell);
                }
            } catch (Exception e) {
                com.lowagie.text.pdf.PdfPCell rightCell = new com.lowagie.text.pdf.PdfPCell();
                rightCell.setBorder(com.lowagie.text.Rectangle.NO_BORDER);
                com.lowagie.text.Paragraph pLabel = new com.lowagie.text.Paragraph("CLINICAL NOTE", docTypeFont);
                pLabel.setAlignment(com.lowagie.text.Element.ALIGN_RIGHT);
                rightCell.addElement(pLabel);
                headerTable.addCell(rightCell);
            }
            doc.add(headerTable);

            // Horizontal Line
            com.lowagie.text.pdf.draw.LineSeparator separator = new com.lowagie.text.pdf.draw.LineSeparator(1.5f, 100, BRAND, com.lowagie.text.Element.ALIGN_CENTER, -5);
            doc.add(separator);
            doc.add(new com.lowagie.text.Paragraph(" "));

            // --- PATIENT & CLINIC DETAILS TAB ---
            com.lowagie.text.pdf.PdfPTable detailsTable = new com.lowagie.text.pdf.PdfPTable(2);
            detailsTable.setWidthPercentage(100);
            detailsTable.setWidths(new float[]{1f, 1f});
            detailsTable.setSpacingAfter(15);

            String patientName = note.getAppointment().getPatient() != null ? note.getAppointment().getPatient().getFullName() : "-";
            String apptDate = note.getAppointment().getStartTime() != null ? note.getAppointment().getStartTime().format(df) : "-";
            String dentist = note.getAppointment().getDentist() != null ? note.getAppointment().getDentist().getFullName() : "-";
            String createdDate = note.getCreatedAt() != null ? note.getCreatedAt().format(df) : "-";

            addStyledCell(detailsTable, "Patient Name:", patientName, labelFont, valueFont, LIGHT_BG, BORDER_COLOR);
            addStyledCell(detailsTable, "Attending Dentist:", "Dr. " + dentist, labelFont, valueFont, LIGHT_BG, BORDER_COLOR);
            addStyledCell(detailsTable, "Appointment Date:", apptDate, labelFont, valueFont, LIGHT_BG, BORDER_COLOR);
            addStyledCell(detailsTable, "Record Created:", createdDate, labelFont, valueFont, LIGHT_BG, BORDER_COLOR);

            doc.add(detailsTable);
            doc.add(new com.lowagie.text.Paragraph(" "));

            // --- NOTE CONTENT SECTION ---
            com.lowagie.text.Paragraph secTitle = new com.lowagie.text.Paragraph("Clinical Details & Assessment", sectionTitleFont);
            secTitle.setSpacingAfter(8);
            doc.add(secTitle);

            com.lowagie.text.pdf.PdfPTable contentTable = new com.lowagie.text.pdf.PdfPTable(1);
            contentTable.setWidthPercentage(100);
            
            com.lowagie.text.pdf.PdfPCell contentCell = new com.lowagie.text.pdf.PdfPCell();
            contentCell.setBackgroundColor(LIGHT_BG);
            contentCell.setBorderColor(BORDER_COLOR);
            contentCell.setPadding(12f);
            
            String notesContent = note.getNotesContent() != null ? note.getNotesContent() : "";
            com.lowagie.text.Paragraph pContent = new com.lowagie.text.Paragraph(notesContent, bodyFont);
            pContent.setLeading(14f);
            contentCell.addElement(pContent);
            contentTable.addCell(contentCell);
            
            doc.add(contentTable);
            doc.add(new com.lowagie.text.Paragraph(" "));

            // --- AUDIT HISTORY SECTION (HEFRA Trail) ---
            List<com.dentaflow.dto.ClinicalNoteEditHistoryDto> historyList = getEditHistory(note.getId());
            if (historyList != null && !historyList.isEmpty()) {
                com.lowagie.text.Paragraph auditTitle = new com.lowagie.text.Paragraph("Note Revision History (HEFRA Compliance Audit Trail)", sectionTitleFont);
                auditTitle.setSpacingBefore(15);
                auditTitle.setSpacingAfter(8);
                doc.add(auditTitle);

                com.lowagie.text.pdf.PdfPTable auditTable = new com.lowagie.text.pdf.PdfPTable(3);
                auditTable.setWidthPercentage(100);
                auditTable.setWidths(new float[]{1.2f, 1.8f, 3f});
                
                addAuditHeaderCell(auditTable, "Timestamp", auditLabelFont, BORDER_COLOR);
                addAuditHeaderCell(auditTable, "Change Type / Reason", auditLabelFont, BORDER_COLOR);
                addAuditHeaderCell(auditTable, "Audit Details", auditLabelFont, BORDER_COLOR);

                for (com.dentaflow.dto.ClinicalNoteEditHistoryDto h : historyList) {
                    addAuditDataCell(auditTable, h.getEditedAt() != null ? h.getEditedAt().format(df) : "-", auditFont, BORDER_COLOR);
                    addAuditDataCell(auditTable, h.getEditSummary() + "\nReason: " + h.getEditReason(), auditFont, BORDER_COLOR);
                    addAuditDataCell(auditTable, "Previous: " + h.getPreviousContent() + "\nNew: " + h.getNewContent(), auditFont, BORDER_COLOR);
                }
                doc.add(auditTable);
            }

            doc.close();
            return baos.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("Failed to generate clinical note PDF: " + e.getMessage(), e);
        }
    }

    private void addStyledCell(com.lowagie.text.pdf.PdfPTable table, String label, String value, com.lowagie.text.Font labelFont, com.lowagie.text.Font valueFont, java.awt.Color bg, java.awt.Color border) {
        com.lowagie.text.pdf.PdfPCell cell = new com.lowagie.text.pdf.PdfPCell();
        cell.setBackgroundColor(bg);
        cell.setBorderColor(border);
        cell.setPadding(8f);
        
        com.lowagie.text.Phrase phrase = new com.lowagie.text.Phrase();
        phrase.add(new com.lowagie.text.Chunk(label + "\n", labelFont));
        phrase.add(new com.lowagie.text.Chunk(value, valueFont));
        
        cell.addElement(phrase);
        table.addCell(cell);
    }

    private void addAuditHeaderCell(com.lowagie.text.pdf.PdfPTable table, String text, com.lowagie.text.Font font, java.awt.Color border) {
        com.lowagie.text.pdf.PdfPCell cell = new com.lowagie.text.pdf.PdfPCell(new com.lowagie.text.Phrase(text, font));
        cell.setBackgroundColor(new java.awt.Color(241, 245, 249));
        cell.setBorderColor(border);
        cell.setPadding(6f);
        table.addCell(cell);
    }

    private void addAuditDataCell(com.lowagie.text.pdf.PdfPTable table, String text, com.lowagie.text.Font font, java.awt.Color border) {
        com.lowagie.text.pdf.PdfPCell cell = new com.lowagie.text.pdf.PdfPCell(new com.lowagie.text.Phrase(text, font));
        cell.setBorderColor(border);
        cell.setPadding(6f);
        table.addCell(cell);
    }
}
