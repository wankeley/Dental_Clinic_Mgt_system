package com.dentaflow.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.UUID;

@Data
public class ClinicalNoteRequestDto {

    @NotNull(message = "Appointment ID is required")
    private UUID appointmentId;

    @NotBlank(message = "Notes content is required")
    private String notesContent;
}
