package com.dentaflow.domain.queue;

import com.dentaflow.domain.appointment.Appointment;
import com.dentaflow.domain.common.BaseEntity;
import com.dentaflow.domain.patient.Patient;
import com.dentaflow.domain.user.User;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "patient_check_ins")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PatientCheckIn extends BaseEntity {

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "appointment_id", nullable = false, unique = true)
    private Appointment appointment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "patient_id", nullable = false)
    private Patient patient;

    @Column(name = "check_in_time", nullable = false)
    private LocalDateTime checkInTime;

    @Column(name = "called_time")
    private LocalDateTime calledTime;

    @Column(name = "seen_time")
    private LocalDateTime seenTime;

    @Column(name = "completed_time")
    private LocalDateTime completedTime;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private Status status = Status.CHECKED_IN;

    @Column(name = "queue_position", nullable = false)
    private int queuePosition;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "checked_in_by_id")
    private User checkedInBy;

    public enum Status {
        CHECKED_IN, CALLED, IN_PROGRESS, COMPLETED, NO_SHOW
    }
}
