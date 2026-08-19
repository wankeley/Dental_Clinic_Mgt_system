package com.dentaflow.dto;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class QueueStatusDto {
    private int patientsWaiting;
    private int patientsCalled;
    private int patientsInProgress;
    private int patientsCompletedToday;
    private long averageWaitTimeMinutes;
    private int totalInQueue;
}
