package com.dentaflow.domain.notification;

import com.dentaflow.domain.common.BaseEntity;
import com.dentaflow.domain.user.User;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import lombok.*;

@Entity
@Table(name = "notifications")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Notification extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recipient_user_id", nullable = false)
    private User recipient;

    @NotBlank
    @Column(nullable = false, length = 150)
    private String title;

    @NotBlank
    @Column(columnDefinition = "TEXT", nullable = false)
    private String message;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Type type;

    @Column(nullable = false)
    @Builder.Default
    private boolean isRead = false;

    @Column(length = 255)
    private String actionUrl; // e.g., "/inventory/batches/123"

    public enum Type {
        SYSTEM_ALERT, LOW_STOCK_ALERT, EXPIRING_BATCH_ALERT, APPOINTMENT_REMINDER,
        QUEUE_UPDATE, TIMEOFF_REQUEST, TIMEOFF_APPROVED, VISIT_SUMMARY_READY,
        PAYMENT_DUE
    }
}
