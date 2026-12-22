package com.dentaflow.domain.clinical;

import com.dentaflow.domain.common.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "treatment_plan_items")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TreatmentPlanItem extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "plan_id", nullable = false)
    private TreatmentPlan plan;

    @Column(name = "tooth_number", length = 20)
    private String toothNumber;

    @Column(name = "procedure_name", nullable = false, length = 200)
    private String procedureName;

    @Column(nullable = false)
    @Builder.Default
    private int phase = 1;

    @Column(nullable = false)
    @Builder.Default
    private int quantity = 1;

    @Column(name = "unit_price", nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal unitPrice = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private Status status = Status.PLANNED;

    @Column(nullable = false)
    @Builder.Default
    private boolean invoiced = false;

    @Column(name = "invoice_number", length = 40)
    private String invoiceNumber;

    @Column(length = 500)
    private String notes;

    @Column(name = "sort_order", nullable = false)
    @Builder.Default
    private int sortOrder = 0;

    private LocalDateTime completedAt;

    public BigDecimal getLineTotal() {
        BigDecimal price = unitPrice != null ? unitPrice : BigDecimal.ZERO;
        return price.multiply(BigDecimal.valueOf(Math.max(quantity, 1)));
    }

    public enum Status {
        PLANNED, COMPLETED, CANCELLED
    }
}
