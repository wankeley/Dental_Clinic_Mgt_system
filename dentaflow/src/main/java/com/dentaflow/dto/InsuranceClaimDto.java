package com.dentaflow.dto;

import com.dentaflow.domain.billing.InsuranceClaim;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Data
@Builder
public class InsuranceClaimDto {
    private UUID id;
    private UUID invoiceId;
    private String invoiceNumber;
    private UUID patientInsuranceId;
    private String providerName;
    private String claimNumber;
    private BigDecimal amountClaimed;
    private BigDecimal amountApproved;
    private LocalDate submissionDate;
    private InsuranceClaim.Status status;
    private String notes;

    public static InsuranceClaimDto fromEntity(InsuranceClaim claim) {
        return InsuranceClaimDto.builder()
                .id(claim.getId())
                .invoiceId(claim.getInvoice().getId())
                .invoiceNumber(claim.getInvoice().getInvoiceNumber())
                .patientInsuranceId(claim.getPatientInsurance().getId())
                .providerName(claim.getPatientInsurance().getProviderName())
                .claimNumber(claim.getClaimNumber())
                .amountClaimed(claim.getAmountClaimed())
                .amountApproved(claim.getAmountApproved())
                .submissionDate(claim.getSubmissionDate())
                .status(claim.getStatus())
                .notes(claim.getNotes())
                .build();
    }
}
