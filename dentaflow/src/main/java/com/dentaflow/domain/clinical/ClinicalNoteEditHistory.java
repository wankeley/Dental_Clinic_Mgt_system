package com.dentaflow.domain.clinical;

import com.dentaflow.domain.common.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Tracks every edit made to a ClinicalNote for HEFRA compliance.
 * Each record captures who edited the note, when, and a snapshot of what changed.
 * This entity is append-only — records should never be updated or deleted.
 */
@Entity
@Table(name = "clinical_note_edit_history")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ClinicalNoteEditHistory extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "clinical_note_id", nullable = false)
    private ClinicalNote clinicalNote;

    @Column(name = "edited_by", nullable = false, length = 100)
    private String editedBy;

    @Column(name = "edited_at", nullable = false)
    private LocalDateTime editedAt;

    @Column(name = "previous_content", columnDefinition = "TEXT")
    private String previousContent;

    @Column(name = "new_content", columnDefinition = "TEXT")
    private String newContent;

    @Column(name = "edit_reason", length = 500)
    private String editReason;

    @PrePersist
    protected void onPrePersist() {
        if (editedAt == null) {
            editedAt = LocalDateTime.now();
        }
    }
}
