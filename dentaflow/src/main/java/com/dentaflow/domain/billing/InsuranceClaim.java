package com.dentaflow.domain.billing;

import com.dentaflow.domain.common.BaseEntity;
import com.dentaflow.domain.patient.Insurance;
import jakarta.persistence.*;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "insurance_claims")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InsuranceClaim extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "invoice_id", nullable = false)
    private Invoice invoice;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "patient_insurance_id", nullable = false)
    private Insurance patientInsurance;

    @Column(length = 100, unique = true)
    private String claimNumber;

    @DecimalMin("0.00")
    @Column(nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal amountClaimed = BigDecimal.ZERO;

    @DecimalMin("0.00")
    @Column(precision = 12, scale = 2)
    private BigDecimal amountApproved; // Null until approved/denied

    @NotNull
    @Column(nullable = false)
    @Builder.Default
    private LocalDate submissionDate = LocalDate.now();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private Status status = Status.SUBMITTED;

    @Column(columnDefinition = "TEXT")
    private String notes;

    public enum Status {
        SUBMITTED, IN_REVIEW, APPROVED, DENIED, PARTIALLY_PAID
    }
}
