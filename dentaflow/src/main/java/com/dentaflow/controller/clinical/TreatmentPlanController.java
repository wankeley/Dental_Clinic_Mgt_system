package com.dentaflow.controller.clinical;

import com.dentaflow.dto.ApiResponse;
import com.dentaflow.dto.InvoiceDto;
import com.dentaflow.service.TreatmentPlanService;
import com.dentaflow.service.TreatmentPlanService.InvoiceFromPlanRequest;
import com.dentaflow.service.TreatmentPlanService.PlanDto;
import com.dentaflow.service.TreatmentPlanService.PlanRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class TreatmentPlanController {

    private static final String CAN_VIEW =
            "hasAuthority('CLINICAL_VIEW') or hasAuthority('BILLING_VIEW') or hasRole('SUPER_ADMIN')";
    private static final String CAN_EDIT = "hasAuthority('CLINICAL_EDIT') or hasRole('SUPER_ADMIN')";

    private final TreatmentPlanService treatmentPlanService;

    @GetMapping("/patients/{patientId}/treatment-plans")
    @PreAuthorize(CAN_VIEW)
    public ApiResponse<List<PlanDto>> getPatientPlans(@PathVariable UUID patientId) {
        return ApiResponse.success(treatmentPlanService.getPlansForPatient(patientId));
    }

    @PostMapping("/patients/{patientId}/treatment-plans")
    @PreAuthorize(CAN_EDIT)
    public ApiResponse<PlanDto> createPlan(@PathVariable UUID patientId, @RequestBody PlanRequest request) {
        return ApiResponse.created("Treatment plan created", treatmentPlanService.createPlan(patientId, request));
    }

    @GetMapping("/treatment-plans/{planId}")
    @PreAuthorize(CAN_VIEW)
    public ApiResponse<PlanDto> getPlan(@PathVariable UUID planId) {
        return ApiResponse.success(treatmentPlanService.getPlan(planId));
    }

    @PutMapping("/treatment-plans/{planId}")
    @PreAuthorize(CAN_EDIT)
    public ApiResponse<PlanDto> updatePlan(@PathVariable UUID planId, @RequestBody PlanRequest request) {
        return ApiResponse.success("Treatment plan updated", treatmentPlanService.updatePlan(planId, request));
    }

    /** Presenting / accepting / declining can be done at the front desk too. */
    @PutMapping("/treatment-plans/{planId}/status")
    @PreAuthorize("hasAuthority('CLINICAL_EDIT') or hasAuthority('BILLING_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<PlanDto> updateStatus(@PathVariable UUID planId, @RequestParam String status) {
        return ApiResponse.success("Plan status updated", treatmentPlanService.updateStatus(planId, status));
    }

    @PutMapping("/treatment-plans/{planId}/items/{itemId}/status")
    @PreAuthorize(CAN_EDIT)
    public ApiResponse<PlanDto> updateItemStatus(@PathVariable UUID planId, @PathVariable UUID itemId,
                                                 @RequestParam String status) {
        return ApiResponse.success("Procedure updated", treatmentPlanService.updateItemStatus(planId, itemId, status));
    }

    @PostMapping("/treatment-plans/{planId}/invoice")
    @PreAuthorize("hasAuthority('BILLING_EDIT') or hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN')")
    public ApiResponse<InvoiceDto> createInvoice(@PathVariable UUID planId,
                                                 @RequestBody(required = false) InvoiceFromPlanRequest request) {
        return ApiResponse.created("Invoice created from treatment plan",
                treatmentPlanService.createInvoiceFromPlan(planId, request));
    }

    @DeleteMapping("/treatment-plans/{planId}")
    @PreAuthorize(CAN_EDIT)
    public ApiResponse<Void> deletePlan(@PathVariable UUID planId) {
        treatmentPlanService.deletePlan(planId);
        return ApiResponse.success("Treatment plan deleted", null);
    }
}
