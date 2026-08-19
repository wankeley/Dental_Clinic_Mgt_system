package com.dentaflow.dto;

import com.dentaflow.domain.appointment.Appointment;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.UUID;

@Data
public class AppointmentRequestDto {

    @NotNull(message = "Patient ID is required")
    private UUID patientId;

    @NotNull(message = "Dentist ID is required")
    private UUID dentistId;

    @NotNull(message = "Start time is required")
    @FutureOrPresent(message = "Appointment must be in the future")
    private LocalDateTime startTime;

    @NotNull(message = "End time is required")
    @FutureOrPresent(message = "Appointment must be in the future")
    private LocalDateTime endTime;

    @Size(max = 255, message = "Reason cannot exceed 255 characters")
    private String reason;

    private Appointment.Priority priority = Appointment.Priority.ROUTINE;

    private String treatmentRoom;

    private String notes;

    private boolean xRayOnly;

    @JsonProperty("isEmergency")
    private boolean isEmergency;

    private String emergencyReason;
}
