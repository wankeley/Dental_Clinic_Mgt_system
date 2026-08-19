package com.dentaflow.dto;

import com.dentaflow.domain.clinical.ClinicalNote;
import com.dentaflow.domain.clinical.ClinicalFile;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Data
@Builder
public class ClinicalNoteDto {

    private UUID id;
    private String notesContent;
    
    private UUID appointmentId;
    private String patientName;
    private String patientInitials;
    private String dentistName;
    private LocalDateTime startTime;
    private String appointmentStatus;
    private LocalDateTime createdAt;
    
    private List<String> attachments;
    private String presentingComplaint;
    private String examination;
    private String diagnosis;
    private String treatmentPlanText;
    private String treatmentText;

    // Edit tracking for HEFRA compliance
    private LocalDateTime updatedAt;
    private String updatedBy;
    private int editCount;
    private List<ClinicalNoteEditHistoryDto> editHistory;

    public static ClinicalNoteDto fromEntity(ClinicalNote note) {
        String pName = note.getAppointment().getPatient().getFullName();
        String initials = "";
        if (pName != null && !pName.trim().isEmpty()) {
             String[] parts = pName.trim().split("\\s+");
             initials += parts[0].charAt(0);
             if (parts.length > 1) {
                 initials += parts[parts.length - 1].charAt(0);
             }
        }
        initials = initials.toUpperCase();

        return ClinicalNoteDto.builder()
                .id(note.getId())
                .notesContent(note.getNotesContent())
                .appointmentId(note.getAppointment().getId())
                .patientName(pName)
                .patientInitials(initials)
                .dentistName(note.getAppointment().getDentist().getFullName())
                .startTime(note.getAppointment().getStartTime())
                .appointmentStatus(note.getAppointment().getStatus().name())
                .createdAt(note.getCreatedAt())
                .attachments(note.getAttachments() != null ? 
                             note.getAttachments().stream().map(ClinicalFile::getOriginalFilename).collect(Collectors.toList()) : 
                             List.of())
                .presentingComplaint(note.getPresentingComplaint())
                .examination(note.getExamination())
                .diagnosis(note.getDiagnosis())
                .treatmentPlanText(note.getTreatmentPlanText())
                .treatmentText(note.getTreatmentText())
                .updatedAt(note.getUpdatedAt())
                .updatedBy(note.getUpdatedBy())
                .editCount(0)
                .editHistory(null)
                .build();
    }

    /**
     * Full mapping including edit history (populated separately to avoid N+1 queries).
     */
    public static ClinicalNoteDto fromEntityWithEditHistory(ClinicalNote note, int editCount, List<ClinicalNoteEditHistoryDto> editHistory) {
        ClinicalNoteDto dto = fromEntity(note);
        dto.setEditCount(editCount);
        dto.setEditHistory(editHistory);
        return dto;
    }
}
