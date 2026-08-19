package com.dentaflow.controller.billing;

import com.dentaflow.dto.billing.ProcedureCatalogDTO;
import com.dentaflow.dto.ApiResponse;
import com.dentaflow.service.billing.ProcedureCatalogService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/settings/procedures")
@RequiredArgsConstructor
public class ProcedureCatalogController {

    private final ProcedureCatalogService service;

    @GetMapping
    @PreAuthorize("hasAuthority('CLINICAL_READ') or hasAuthority('BILLING_READ') or hasAuthority('SETTINGS_READ') or hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN') or hasRole('DENTIST') or hasRole('RECEPTIONIST')")
    public ResponseEntity<ApiResponse<List<ProcedureCatalogDTO>>> getAllProcedures(
            @RequestParam(required = false, defaultValue = "false") boolean activeOnly) {
        return ResponseEntity.ok(ApiResponse.success(service.getAllProcedures(activeOnly)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('CLINICAL_READ') or hasAuthority('BILLING_READ') or hasAuthority('SETTINGS_READ') or hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN') or hasRole('DENTIST') or hasRole('RECEPTIONIST')")
    public ResponseEntity<ApiResponse<ProcedureCatalogDTO>> getProcedureById(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success(service.getProcedureById(id)));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('SETTINGS_WRITE') or hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN')")
    public ResponseEntity<ApiResponse<ProcedureCatalogDTO>> createProcedure(@RequestBody ProcedureCatalogDTO dto) {
        return ResponseEntity.ok(ApiResponse.success(service.createProcedure(dto)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('SETTINGS_WRITE') or hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN')")
    public ResponseEntity<ApiResponse<ProcedureCatalogDTO>> updateProcedure(@PathVariable UUID id, @RequestBody ProcedureCatalogDTO dto) {
        return ResponseEntity.ok(ApiResponse.success(service.updateProcedure(id, dto)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('SETTINGS_WRITE') or hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN')")
    public ResponseEntity<ApiResponse<Void>> deleteProcedure(@PathVariable UUID id) {
        service.deleteProcedure(id);
        return ResponseEntity.ok(ApiResponse.success(null));
    }
}
