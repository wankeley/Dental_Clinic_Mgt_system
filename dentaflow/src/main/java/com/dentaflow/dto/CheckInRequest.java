package com.dentaflow.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.UUID;

@Data
public class CheckInRequest {
    @NotNull
    private UUID appointmentId;

    private String notes;
}
