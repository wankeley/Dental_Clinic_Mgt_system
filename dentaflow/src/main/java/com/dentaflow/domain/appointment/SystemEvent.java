package com.dentaflow.domain.appointment;

import com.dentaflow.domain.common.BaseEntity;
import com.dentaflow.domain.resource.Resource;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "system_events")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SystemEvent extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resource_id", nullable = false)
    private Resource resource;

    @Column(nullable = false)
    private LocalDateTime startTime;

    @Column(nullable = false)
    private LocalDateTime endTime;

    @Column(nullable = false)
    private String title; // E.g., LUNCH BREAK, MAINTENANCE

    @Column(length = 255)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private EventType eventType = EventType.BLOCKED_TIME;

    public enum EventType {
        BLOCKED_TIME,
        LUNCH,
        MAINTENANCE
    }
}
