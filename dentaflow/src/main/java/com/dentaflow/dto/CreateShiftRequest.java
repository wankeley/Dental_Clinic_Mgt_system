package com.dentaflow.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

@Data
public class CreateShiftRequest {
    @NotNull
    private UUID userId;

    @NotNull
    private LocalDate shiftDate;

    @NotNull
    private LocalTime startTime;

    @NotNull
    private LocalTime endTime;

    private LocalTime breakStartTime;
    private LocalTime breakEndTime;
    private String notes;
    private boolean isEmergency;
}
