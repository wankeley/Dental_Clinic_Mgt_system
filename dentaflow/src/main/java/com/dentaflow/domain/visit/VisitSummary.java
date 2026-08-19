package com.dentaflow.domain.visit;

import com.dentaflow.domain.appointment.Appointment;
import com.dentaflow.domain.common.BaseEntity;
import com.dentaflow.domain.patient.Patient;
import com.dentaflow.domain.user.User;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "visit_summaries")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VisitSummary extends BaseEntity {

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "appointment_id", nullable = false, unique = true)
    private Appointment appointment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "patient_id", nullable = false)
    private Patient patient;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "generated_by_id")
    private User generatedBy;

    @Column(name = "presenting_complaint", columnDefinition = "TEXT")
    private String presentingComplaint;

    @Column(name = "examination", columnDefinition = "TEXT")
    private String examination;

    @Column(name = "procedures_performed", columnDefinition = "TEXT")
    private String proceduresPerformed;

    @Column(name = "diagnosis_summary", columnDefinition = "TEXT")
    private String diagnosisSummary;

    @Column(name = "follow_up_instructions", columnDefinition = "TEXT")
    private String followUpInstructions;

    @Column(name = "medication_instructions", columnDefinition = "TEXT")
    private String medicationInstructions;

    @Column(name = "next_appointment_date")
    private LocalDateTime nextAppointmentDate;

    @Column(name = "next_appointment_reason", length = 255)
    private String nextAppointmentReason;

    @Column(name = "home_care_tips", columnDefinition = "TEXT")
    private String homeCareTips;

    @Column(name = "additional_notes", columnDefinition = "TEXT")
    private String additionalNotes;

    @Column(name = "cost_breakdown", columnDefinition = "TEXT")
    private String costBreakdown;

    @Column(name = "total_charged", precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal totalCharged = BigDecimal.ZERO;

    @Column(name = "insurance_covered", precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal insuranceCovered = BigDecimal.ZERO;

    @Column(name = "patient_owes", precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal patientOwes = BigDecimal.ZERO;

    @Column(name = "amount_paid", precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal amountPaid = BigDecimal.ZERO;

    @Column(name = "balance_due", precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal balanceDue = BigDecimal.ZERO;

    @Column(name = "signed_by_dentist", nullable = false)
    @Builder.Default
    private boolean signedByDentist = false;

    @Column(name = "dentist_signature_timestamp")
    private LocalDateTime dentistSignatureTimestamp;
}
