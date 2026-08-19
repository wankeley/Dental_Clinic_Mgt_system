package com.dentaflow.dto;

import com.dentaflow.domain.scheduling.Shift;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

@Data
@Builder
public class ShiftDto {
    private UUID id;
    private UUID userId;
    private String userName;
    private LocalDate shiftDate;
    private LocalTime startTime;
    private LocalTime endTime;
    private LocalTime breakStartTime;
    private LocalTime breakEndTime;
    private Shift.Status status;
    private String notes;

    public static ShiftDto fromEntity(Shift entity) {
        return ShiftDto.builder()
                .id(entity.getId())
                .userId(entity.getUser().getId())
                .userName(entity.getUser().getFullName())
                .shiftDate(entity.getShiftDate())
                .startTime(entity.getStartTime())
                .endTime(entity.getEndTime())
                .breakStartTime(entity.getBreakStartTime())
                .breakEndTime(entity.getBreakEndTime())
                .status(entity.getStatus())
                .notes(entity.getNotes())
                .build();
    }
}
