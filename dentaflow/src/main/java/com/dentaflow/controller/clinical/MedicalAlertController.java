package com.dentaflow.controller.clinical;

import com.dentaflow.dto.ApiResponse;
import com.dentaflow.service.MedicalAlertService;
import com.dentaflow.service.MedicalAlertService.MedicalAlertDto;
import com.dentaflow.service.MedicalAlertService.MedicalAlertRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/patients/{patientId}/medical-alerts")
@RequiredArgsConstructor
public class MedicalAlertController {

    private final MedicalAlertService medicalAlertService;

    @GetMapping
    @PreAuthorize("hasAuthority('PATIENT_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<MedicalAlertDto> get(@PathVariable UUID patientId) {
        return ApiResponse.success(medicalAlertService.get(patientId));
    }

    @PutMapping
    @PreAuthorize("hasAuthority('PATIENT_EDIT') or hasAuthority('CLINICAL_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<MedicalAlertDto> save(@PathVariable UUID patientId, @RequestBody MedicalAlertRequest request) {
        return ApiResponse.success("Medical alerts saved", medicalAlertService.save(patientId, request));
    }
}
