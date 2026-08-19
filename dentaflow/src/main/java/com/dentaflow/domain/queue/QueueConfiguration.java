package com.dentaflow.domain.queue;

import com.dentaflow.domain.common.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "queue_configuration")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class QueueConfiguration extends BaseEntity {

    @Column(name = "max_queue_size", nullable = false)
    @Builder.Default
    private int maxQueueSize = 20;

    @Column(name = "estimated_minutes_per_visit", nullable = false)
    @Builder.Default
    private int estimatedMinutesPerVisit = 30;

    @Column(name = "allow_walk_ins", nullable = false)
    @Builder.Default
    private boolean allowWalkIns = true;

    @Column(name = "auto_call_next", nullable = false)
    @Builder.Default
    private boolean autoCallNext = false;
}
