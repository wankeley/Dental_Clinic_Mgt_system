package com.dentaflow.controller.clinical;

import com.dentaflow.dto.ApiResponse;
import com.dentaflow.service.DentalChartService;
import com.dentaflow.service.DentalChartService.ChartEntryDto;
import com.dentaflow.service.DentalChartService.ChartEntryRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/patients/{patientId}/dental-chart")
@RequiredArgsConstructor
public class DentalChartController {

    private final DentalChartService dentalChartService;

    @GetMapping
    @PreAuthorize("hasAuthority('CLINICAL_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<List<ChartEntryDto>> getChart(@PathVariable UUID patientId,
                                                     @RequestParam(defaultValue = "false") boolean includeHistory) {
        return ApiResponse.success(dentalChartService.getChart(patientId, includeHistory));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('CLINICAL_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<List<ChartEntryDto>> addEntries(@PathVariable UUID patientId,
                                                       @RequestBody List<ChartEntryRequest> entries) {
        return ApiResponse.created("Tooth chart updated", dentalChartService.addEntries(patientId, entries));
    }

    @DeleteMapping("/{entryId}")
    @PreAuthorize("hasAuthority('CLINICAL_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<Void> resolveEntry(@PathVariable UUID patientId, @PathVariable UUID entryId) {
        dentalChartService.resolveEntry(patientId, entryId);
        return ApiResponse.success("Finding resolved", null);
    }
}
