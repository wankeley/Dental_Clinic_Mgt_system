package com.dentaflow.service;

import com.dentaflow.audit.AuditLogService;
import com.dentaflow.domain.billing.InsuranceClaim;
import com.dentaflow.domain.billing.Invoice;
import com.dentaflow.domain.billing.Payment;
import com.dentaflow.dto.InsuranceClaimDto;
import com.dentaflow.exception.ResourceNotFoundException;
import com.dentaflow.repository.InsuranceClaimRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class InsuranceClaimService {

    private final InsuranceClaimRepository claimRepository;
    private final PaymentService paymentService;
    private final AuditLogService auditLogService;

    @Transactional
    public InsuranceClaimDto updateClaimStatus(UUID claimId, InsuranceClaim.Status status, BigDecimal approvedAmount, String refNumber) {
        InsuranceClaim claim = claimRepository.findById(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("InsuranceClaim", "id", claimId));

        claim.setStatus(status);
        
        if (status == InsuranceClaim.Status.APPROVED || status == InsuranceClaim.Status.PARTIALLY_PAID) {
            if (approvedAmount != null && approvedAmount.compareTo(BigDecimal.ZERO) > 0) {
                claim.setAmountApproved(approvedAmount);
                
                // Automatically register an INSURANCE_PAYOUT payment against the invoice
                log.info("Claim approved. Registering auto-payment of {} for Invoice {}", approvedAmount, claim.getInvoice().getInvoiceNumber());
                paymentService.registerPayment(claim.getInvoice().getId(), approvedAmount, Payment.PaymentMethod.INSURANCE_PAYOUT, refNumber);
            }
        }

        claim = claimRepository.save(claim);

        auditLogService.log("CLAIM_UPDATED", "InsuranceClaim", claim.getId().toString(), 
                "Claim " + claim.getClaimNumber() + " status updated to " + status);

        return InsuranceClaimDto.fromEntity(claim);
    }
}
