package com.dentaflow.dto;

import com.dentaflow.domain.queue.QueueConfiguration;
import lombok.Builder;
import lombok.Data;

import java.util.UUID;

@Data
@Builder
public class QueueConfigurationDto {
    private UUID id;
    private int maxQueueSize;
    private int estimatedMinutesPerVisit;
    private boolean allowWalkIns;
    private boolean autoCallNext;

    public static QueueConfigurationDto fromEntity(QueueConfiguration entity) {
        return QueueConfigurationDto.builder()
                .id(entity.getId())
                .maxQueueSize(entity.getMaxQueueSize())
                .estimatedMinutesPerVisit(entity.getEstimatedMinutesPerVisit())
                .allowWalkIns(entity.isAllowWalkIns())
                .autoCallNext(entity.isAutoCallNext())
                .build();
    }
}
