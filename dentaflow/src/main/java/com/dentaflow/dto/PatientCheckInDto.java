package com.dentaflow.dto;

import com.dentaflow.domain.queue.PatientCheckIn;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.UUID;

@Data
@Builder
public class PatientCheckInDto {
    private UUID id;
    private UUID appointmentId;
    private UUID patientId;
    private String patientName;
    private String dentistName;
    private String reason;
    private LocalDateTime appointmentStartTime;
    private LocalDateTime checkInTime;
    private LocalDateTime calledTime;
    private LocalDateTime seenTime;
    private LocalDateTime completedTime;
    private PatientCheckIn.Status status;
    private int queuePosition;
    private long waitTimeMinutes;
    private String notes;
    private String checkedInByName;
    private boolean xRayOnly;

    public static PatientCheckInDto fromEntity(PatientCheckIn entity) {
        long waitMinutes = 0;
        if (entity.getCheckInTime() != null) {
            LocalDateTime endTime = entity.getSeenTime() != null ? entity.getSeenTime() :
                                    entity.getCalledTime() != null ? entity.getCalledTime() :
                                    LocalDateTime.now();
            waitMinutes = java.time.Duration.between(entity.getCheckInTime(), endTime).toMinutes();
        }

        return PatientCheckInDto.builder()
                .id(entity.getId())
                .appointmentId(entity.getAppointment().getId())
                .patientId(entity.getPatient().getId())
                .patientName(entity.getPatient().getFullName())
                .dentistName(entity.getAppointment().getDentist().getFullName())
                .reason(entity.getAppointment().getReason())
                .appointmentStartTime(entity.getAppointment().getStartTime())
                .checkInTime(entity.getCheckInTime())
                .calledTime(entity.getCalledTime())
                .seenTime(entity.getSeenTime())
                .completedTime(entity.getCompletedTime())
                .status(entity.getStatus())
                .queuePosition(entity.getQueuePosition())
                .waitTimeMinutes(waitMinutes)
                .notes(entity.getNotes())
                .checkedInByName(entity.getCheckedInBy() != null ? entity.getCheckedInBy().getFullName() : null)
                .xRayOnly(entity.getAppointment() != null && entity.getAppointment().isXRayOnly())
                .build();
    }
}
