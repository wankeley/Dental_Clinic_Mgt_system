package com.dentaflow.dto;

import com.dentaflow.domain.appointment.Appointment;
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
public class AppointmentSummaryDto {

    private UUID id;
    private String patientName;
    private LocalDateTime startTime;
    private String reason;

    public static AppointmentSummaryDto fromEntity(Appointment a) {
        return AppointmentSummaryDto.builder()
                .id(a.getId())
                .patientName(a.getPatient().getFullName())
                .startTime(a.getStartTime())
                .reason(a.getReason())
                .build();
    }
}
