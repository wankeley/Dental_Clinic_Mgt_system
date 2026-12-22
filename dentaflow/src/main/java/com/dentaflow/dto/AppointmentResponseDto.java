package com.dentaflow.dto;

import com.dentaflow.domain.appointment.Appointment;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.UUID;

@Data
@Builder
public class AppointmentResponseDto {

    private UUID id;
    private UUID patientId;
    private String patientName;
    private UUID dentistId;
    private String dentistName;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private String reason;
    private Appointment.Status status;
    private Appointment.Priority priority;
    private String treatmentRoom;

    private String notes;
    private LocalDateTime arrivalTime;
    private LocalDateTime treatmentStartTime;
    private LocalDateTime treatmentEndTime;
    
    private boolean xRayOnly;
    @JsonProperty("isEmergency")
    private boolean isEmergency;
    private String emergencyReason;
    
    @JsonProperty("isCheckedIn")
    private boolean isCheckedIn;
    private Long waitTimeMinutes;
    
    private boolean hasClinicalNote;
    private String patientMedicalAlert;

    public static AppointmentResponseDto fromEntity(Appointment appointment) {
        return AppointmentResponseDto.builder()
                .id(appointment.getId())
                .patientId(appointment.getPatient().getId())
                .patientName(appointment.getPatient().getFullName())
                .dentistId(appointment.getDentist().getId())
                .dentistName(appointment.getDentist().getFullName())
                .startTime(appointment.getStartTime())
                .endTime(appointment.getEndTime())
                .reason(appointment.getReason())
                .status(appointment.getStatus())
                .priority(appointment.getPriority())
                .treatmentRoom(appointment.getTreatmentRoom())

                .notes(appointment.getNotes())
                .arrivalTime(appointment.getArrivalTime())
                .treatmentStartTime(appointment.getTreatmentStartTime())
                .treatmentEndTime(appointment.getTreatmentEndTime())
                .xRayOnly(appointment.isXRayOnly())
                .isEmergency(appointment.isEmergency())
                .emergencyReason(appointment.getEmergencyReason())
                .hasClinicalNote(false) // Default to false, will be set by service
                .patientMedicalAlert(PatientResponseDto.buildMedicalAlert(appointment.getPatient()))
                .build();
    }
}
