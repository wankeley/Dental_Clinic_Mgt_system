package com.dentaflow.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * DTO for clinical note edit history entries.
 * Used to display "Edited by Dr. John on 08/05/2026 14:30" on the frontend.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ClinicalNoteEditHistoryDto {

    private UUID id;
    private UUID clinicalNoteId;
    private String editedBy;
    private LocalDateTime editedAt;
    private String previousContent;
    private String newContent;
    private String editReason;

    /**
     * Human-readable summary for display, e.g.:
     * "Edited by Dr. John on 08/05/2026 14:30"
     */
    private String editSummary;
}
