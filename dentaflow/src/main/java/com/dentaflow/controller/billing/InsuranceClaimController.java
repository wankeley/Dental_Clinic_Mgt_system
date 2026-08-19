package com.dentaflow.controller.billing;

import com.dentaflow.domain.billing.InsuranceClaim;
import com.dentaflow.dto.ApiResponse;
import com.dentaflow.dto.InsuranceClaimDto;
import com.dentaflow.service.InsuranceClaimService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.UUID;

@RestController
@RequestMapping("/api/billing/insurance-claims")
@RequiredArgsConstructor
public class InsuranceClaimController {

    private final InsuranceClaimService insuranceClaimService;

    @PutMapping("/{claimId}/status")
    @PreAuthorize("hasAuthority('BILLING_EDIT')")
    public ApiResponse<InsuranceClaimDto> updateClaimStatus(
            @PathVariable UUID claimId,
            @RequestParam InsuranceClaim.Status status,
            @RequestParam(required = false) BigDecimal approvedAmount,
            @RequestParam(required = false) String referenceNumber) {
        
        InsuranceClaimDto updatedClaim = insuranceClaimService.updateClaimStatus(claimId, status, approvedAmount, referenceNumber);
        return ApiResponse.success("Claim status updated successfully", updatedClaim);
    }
}
