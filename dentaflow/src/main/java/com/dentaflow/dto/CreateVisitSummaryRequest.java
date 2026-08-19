package com.dentaflow.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class CreateVisitSummaryRequest {
    private String proceduresPerformed;
    private String examination;
    private String diagnosisSummary;
    private String followUpInstructions;
    private String medicationInstructions;
    private LocalDateTime nextAppointmentDate;
    private String nextAppointmentReason;
    private String homeCareTips;
    private String additionalNotes;
    private BigDecimal totalCharged;
    private BigDecimal insuranceCovered;
    private BigDecimal patientOwes;
    private BigDecimal amountPaid;
    private BigDecimal balanceDue;
}
