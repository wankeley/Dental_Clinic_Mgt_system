package com.dentaflow.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AppointmentDueNotificationDto {
    private UUID appointmentId;
    private String patientName;
    private String dentistName;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private String reason;
    private String treatmentRoom;
    private Integer minutesUntilDue;
    private boolean globallyDismissed;
}
