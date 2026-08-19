package com.dentaflow.dto;

import com.dentaflow.domain.scheduling.ApprovalStatus;
import com.dentaflow.domain.scheduling.DentistAvailability;
import lombok.Builder;
import lombok.Data;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.UUID;

@Data
@Builder
public class DentistAvailabilityDto {
    private UUID id;
    private UUID userId;
    private String userName;
    private DayOfWeek dayOfWeek;
    private LocalTime startTime;
    private LocalTime endTime;
    private boolean isActive;
    private ApprovalStatus approvalStatus;

    public static DentistAvailabilityDto fromEntity(DentistAvailability entity) {
        return DentistAvailabilityDto.builder()
                .id(entity.getId())
                .userId(entity.getUser().getId())
                .userName(entity.getUser().getFullName())
                .dayOfWeek(entity.getDayOfWeek())
                .startTime(entity.getStartTime())
                .endTime(entity.getEndTime())
                .isActive(entity.isActive())
                .approvalStatus(entity.getApprovalStatus())
                .build();
    }
}
