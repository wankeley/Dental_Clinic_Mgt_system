package com.dentaflow.dto;

import com.dentaflow.domain.visit.VisitSummary;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Data
@Builder
public class VisitSummaryDto {
    private UUID id;
    private LocalDateTime createdAt;
    private LocalDateTime appointmentDate;
    private String dentistName;
    private String presentingComplaint;
    private String examination;
    private String proceduresPerformed;
    private String diagnosisSummary;
    private String followUpInstructions;
    private String medicationInstructions;
    private String homeCareTips;
    private String additionalNotes;
    private String nextAppointmentReason;
    private LocalDateTime nextAppointmentDate;
    private String costBreakdown;
    private BigDecimal totalCharged;
    private BigDecimal insuranceCovered;
    private BigDecimal patientOwes;
    private BigDecimal amountPaid;
    private BigDecimal balanceDue;
    private boolean signedByDentist;

    private UUID patientId;
    private String patientName;
    private String patientPhone;

    public static VisitSummaryDto fromEntity(VisitSummary v) {
        if (v == null) return null;
        return VisitSummaryDto.builder()
                .id(v.getId())
                .createdAt(v.getCreatedAt())
                .appointmentDate(v.getAppointment() != null ? v.getAppointment().getStartTime() : null)
                .dentistName(v.getAppointment() != null && v.getAppointment().getDentist() != null ? v.getAppointment().getDentist().getFullName() : null)
                .patientId(v.getPatient() != null ? v.getPatient().getId() : null)
                .patientName(v.getPatient() != null ? v.getPatient().getFullName() : null)
                .patientPhone(v.getPatient() != null ? v.getPatient().getPhone() : null)
                .presentingComplaint(v.getPresentingComplaint())
                .examination(v.getExamination())
                .proceduresPerformed(v.getProceduresPerformed())
                .diagnosisSummary(v.getDiagnosisSummary())
                .followUpInstructions(v.getFollowUpInstructions())
                .medicationInstructions(v.getMedicationInstructions())
                .homeCareTips(v.getHomeCareTips())
                .additionalNotes(v.getAdditionalNotes())
                .nextAppointmentReason(v.getNextAppointmentReason())
                .nextAppointmentDate(v.getNextAppointmentDate())
                .costBreakdown(v.getCostBreakdown())
                .totalCharged(v.getTotalCharged())
                .insuranceCovered(v.getInsuranceCovered())
                .patientOwes(v.getPatientOwes())
                .amountPaid(v.getAmountPaid())
                .balanceDue(v.getBalanceDue())
                .signedByDentist(v.isSignedByDentist())
                .build();
    }
}

