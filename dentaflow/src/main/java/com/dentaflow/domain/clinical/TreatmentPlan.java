package com.dentaflow.domain.clinical;

import com.dentaflow.domain.common.BaseEntity;
import com.dentaflow.domain.patient.Patient;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * A phased treatment plan / cost estimate presented to a patient.
 */
@Entity
@Table(name = "treatment_plans", indexes = {
        @Index(name = "idx_tplan_patient", columnList = "patient_id")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TreatmentPlan extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "patient_id", nullable = false)
    private Patient patient;

    @Column(nullable = false, length = 200)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private Status status = Status.DRAFT;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @Column(name = "created_by_name", length = 150)
    private String createdByName;

    private LocalDateTime presentedAt;
    private LocalDateTime acceptedAt;
    private LocalDateTime completedAt;

    @OneToMany(mappedBy = "plan", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("phase ASC, sortOrder ASC")
    @Builder.Default
    private List<TreatmentPlanItem> items = new ArrayList<>();

    public BigDecimal getEstimatedTotal() {
        return items.stream()
                .filter(i -> i.getStatus() != TreatmentPlanItem.Status.CANCELLED)
                .map(TreatmentPlanItem::getLineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public enum Status {
        DRAFT, PRESENTED, ACCEPTED, IN_PROGRESS, COMPLETED, DECLINED
    }
}
