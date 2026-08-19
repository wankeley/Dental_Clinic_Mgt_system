package com.dentaflow.dto;

import com.dentaflow.domain.scheduling.TimeOff;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;
import java.util.UUID;

@Data
@Builder
public class TimeOffDto {
    private UUID id;
    private UUID userId;
    private String userName;
    private LocalDate startDate;
    private LocalDate endDate;
    private TimeOff.Reason reason;
    private TimeOff.Status status;
    private UUID approvedById;
    private String approvedByName;
    private String notes;

    public static TimeOffDto fromEntity(TimeOff entity) {
        return TimeOffDto.builder()
                .id(entity.getId())
                .userId(entity.getUser().getId())
                .userName(entity.getUser().getFullName())
                .startDate(entity.getStartDate())
                .endDate(entity.getEndDate())
                .reason(entity.getReason())
                .status(entity.getStatus())
                .approvedById(entity.getApprovedBy() != null ? entity.getApprovedBy().getId() : null)
                .approvedByName(entity.getApprovedBy() != null ? entity.getApprovedBy().getFullName() : null)
                .notes(entity.getNotes())
                .build();
    }
}
