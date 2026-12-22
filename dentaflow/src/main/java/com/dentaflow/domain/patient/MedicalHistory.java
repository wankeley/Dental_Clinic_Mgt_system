package com.dentaflow.domain.patient;

import com.dentaflow.domain.common.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "medical_histories")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MedicalHistory extends BaseEntity {

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "patient_id", nullable = false, unique = true)
    private Patient patient;

    @Column(columnDefinition = "TEXT")
    private String allergies;

    @Column(columnDefinition = "TEXT")
    private String underlyingConditions;

    @Column(columnDefinition = "TEXT")
    private String currentMedications;

    /** Comma-separated quick flags, e.g. "HYPERTENSION,DIABETES,SICKLE_CELL". */
    @Column(name = "condition_flags", length = 500)
    private String conditionFlags;

    @Column(name = "blood_group", length = 10)
    private String bloodGroup;
}
