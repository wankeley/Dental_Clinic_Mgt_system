package com.dentaflow.controller;

import com.dentaflow.csv.CsvImportService;
import com.dentaflow.dto.ApiResponse;
import com.dentaflow.dto.PagedResponse;
import com.dentaflow.dto.PatientRequestDto;
import com.dentaflow.dto.PatientResponseDto;
import com.dentaflow.dto.PatientCreditDto;
import com.dentaflow.service.PatientCreditService;
import com.dentaflow.service.PatientCsvImportService;
import com.dentaflow.service.PatientService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/patients")
@RequiredArgsConstructor
public class PatientController {

    private final PatientService patientService;
    private final PatientCsvImportService patientCsvImportService;
    private final PatientCreditService patientCreditService;

    @GetMapping
    @PreAuthorize("hasAuthority('PATIENT_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<PagedResponse<PatientResponseDto>> searchPatients(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) LocalDate registeredFrom,
            @RequestParam(required = false) LocalDate registeredTo,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "updatedAt,desc") String sort) {
        
        org.springframework.data.domain.Sort sortOrder = org.springframework.data.domain.Sort.by(
            org.springframework.data.domain.Sort.Order.desc("updatedAt")
        );
        Pageable pageable = PageRequest.of(page, size, sortOrder);
        return ApiResponse.success(patientService.searchPatients(keyword, registeredFrom, registeredTo, pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('PATIENT_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<PatientResponseDto> getPatient(@PathVariable UUID id) {
        return ApiResponse.success(patientService.getPatient(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('PATIENT_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<PatientResponseDto> updatePatient(@PathVariable UUID id, @Valid @RequestBody PatientRequestDto request) {
        return ApiResponse.success("Patient updated successfully", patientService.updatePatient(id, request));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('PATIENT_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<PatientResponseDto> createPatient(@Valid @RequestBody PatientRequestDto request) {
        return ApiResponse.created("Patient created successfully", patientService.createPatient(request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('PATIENT_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<Void> deletePatient(@PathVariable UUID id) {
        patientService.deletePatient(id);
        return ApiResponse.success("Patient soft-deleted successfully", null);
    }

    @PutMapping("/{id}/restore")
    @PreAuthorize("hasAuthority('PATIENT_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<Void> restorePatient(@PathVariable UUID id) {
        patientService.restorePatient(id);
        return ApiResponse.success("Patient restored successfully", null);
    }

    @PostMapping("/import")
    @PreAuthorize("hasAuthority('PATIENT_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<CsvImportService.CsvImportResult> importPatients(@RequestParam("file") MultipartFile file) {
        return ApiResponse.success("Import completed", patientCsvImportService.importPatients(file));
    }

    // ── Patient Credits (Read-Only) ──
    // Credits are only updated via billing workflows (refunds)

    @GetMapping("/{id}/credits")
    @PreAuthorize("hasAuthority('PATIENT_VIEW') or hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN') or hasRole('RECEPTIONIST')")
    public ApiResponse<java.util.List<PatientCreditDto>> getCreditHistory(@PathVariable UUID id) {
        return ApiResponse.success(patientCreditService.getCreditHistory(id));
    }
}
