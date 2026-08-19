package com.dentaflow.domain.clinical;

import com.dentaflow.domain.appointment.Appointment;
import com.dentaflow.domain.common.BaseEntity;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import lombok.*;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "clinical_notes")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ClinicalNote extends BaseEntity {

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "appointment_id", nullable = false, unique = true)
    private Appointment appointment;

    @NotBlank
    @Column(columnDefinition = "TEXT", nullable = false)
    private String notesContent; 

    // Extracted visit summary fields (nullable, derived from notesContent)
    @Column(columnDefinition = "TEXT")
    private String presentingComplaint;

    @Column(columnDefinition = "TEXT")
    private String examination;

    @Column(columnDefinition = "TEXT")
    private String diagnosis;

    @Column(columnDefinition = "TEXT")
    private String treatmentPlanText;

    @Column(columnDefinition = "TEXT")
    private String treatmentText;

    // Direct mapping to attached files (like X-Rays, intra-oral photos)
    @OneToMany(mappedBy = "clinicalNote", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<ClinicalFile> attachments = new ArrayList<>();
}
