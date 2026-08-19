package com.dentaflow.domain.notification;

import com.dentaflow.domain.common.BaseEntity;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "dismissed_appointment_notifications")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DismissedAppointmentNotification extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = true)
    private UUID userId;

    @Column(name = "appointment_id", nullable = false)
    private UUID appointmentId;

    @Column(name = "dismissed_at", nullable = false)
    private LocalDateTime dismissedAt;

    @Column(name = "globally_dismissed", nullable = false)
    private boolean globallyDismissed;
}
