package com.dentaflow.domain.appointment;


import com.dentaflow.domain.common.BaseEntity;
import com.dentaflow.domain.patient.Patient;
import com.dentaflow.domain.user.User;
import jakarta.persistence.*;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "appointments")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Appointment extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "patient_id", nullable = false)
    private Patient patient;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "dentist_id", nullable = false)
    private User dentist;

    @NotNull
    @Column(nullable = false)
    private LocalDateTime startTime;

    @NotNull
    @Column(nullable = false)
    private LocalDateTime endTime;

    @Column(length = 255)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private Status status = Status.SCHEDULED;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private Priority priority = Priority.ROUTINE;

    @Column(length = 100)
    private String treatmentRoom; // e.g., "Room 1", "Chair A"


    @Column(columnDefinition = "TEXT")
    private String notes;

    @Column(name = "x_ray_only", nullable = false)
    @Builder.Default
    private boolean xRayOnly = false;

    @Column(name = "is_emergency", nullable = false)
    @Builder.Default
    private boolean isEmergency = false;

    @Column(name = "emergency_reason")
    private String emergencyReason;

    @Column(name = "arrival_time")
    private LocalDateTime arrivalTime;

    @Column(name = "treatment_start_time")
    private LocalDateTime treatmentStartTime;

    @Column(name = "treatment_end_time")
    private LocalDateTime treatmentEndTime;

    @Column(name = "invoice_generated", nullable = false)
    @Builder.Default
    private boolean invoiceGenerated = false;

    public enum Status {
        SCHEDULED, CONFIRMED, WAITING, IN_TREATMENT, COMPLETED, CANCELLED, NO_SHOW
    }

    public enum Priority {
        ROUTINE, URGENT, EMERGENCY, FOLLOW_UP
    }
}
