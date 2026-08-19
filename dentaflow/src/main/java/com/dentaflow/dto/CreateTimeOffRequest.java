package com.dentaflow.dto;

import com.dentaflow.domain.scheduling.TimeOff;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;
import java.util.UUID;

@Data
public class CreateTimeOffRequest {
    @NotNull
    private UUID userId;

    @NotNull
    private LocalDate startDate;

    @NotNull
    private LocalDate endDate;

    @NotNull
    private TimeOff.Reason reason;

    private String notes;
}
