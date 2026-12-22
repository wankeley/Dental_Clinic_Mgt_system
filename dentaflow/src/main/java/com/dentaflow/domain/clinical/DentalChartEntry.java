package com.dentaflow.domain.clinical;

import com.dentaflow.domain.common.BaseEntity;
import com.dentaflow.domain.patient.Patient;
import jakarta.persistence.*;
import lombok.*;

/**
 * A single finding recorded against one tooth on the patient's odontogram
 * (FDI two-digit notation, e.g. 11-48 permanent, 51-85 primary).
 * Multiple active entries per tooth are allowed (e.g. FILLING + CARIES).
 * Resolving an entry soft-deletes it so the history is preserved.
 */
@Entity
@Table(name = "dental_chart_entries", indexes = {
        @Index(name = "idx_chart_patient", columnList = "patient_id")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DentalChartEntry extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "patient_id", nullable = false)
    private Patient patient;

    @Column(name = "tooth_number", nullable = false, length = 3)
    private String toothNumber;

    /** Affected surfaces, e.g. "MOD" (Mesial, Occlusal, Distal, Buccal, Lingual). */
    @Column(length = 10)
    private String surfaces;

    @Enumerated(EnumType.STRING)
    @Column(name = "tooth_condition", nullable = false, length = 30)
    private Condition condition;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @Column(name = "recorded_by_name", length = 150)
    private String recordedByName;

    public enum Condition {
        CARIES, FILLING, CROWN, ROOT_CANAL, MISSING, EXTRACTION_NEEDED, IMPLANT,
        BRIDGE, FRACTURE, SEALANT, VENEER, IMPACTED, MOBILITY, WATCH
    }
}
