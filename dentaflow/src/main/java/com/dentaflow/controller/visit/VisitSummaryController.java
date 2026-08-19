package com.dentaflow.controller.visit;

import com.dentaflow.dto.ApiResponse;
import com.dentaflow.dto.CreateVisitSummaryRequest;
import com.dentaflow.dto.VisitSummaryDto;
import com.dentaflow.security.CustomUserDetails;
import com.dentaflow.service.VisitSummaryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/visit-summary")
@RequiredArgsConstructor
public class VisitSummaryController {

    private final VisitSummaryService summaryService;

    @PostMapping("/generate/{appointmentId}")
    @PreAuthorize("hasAuthority('VISIT_SUMMARY_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<VisitSummaryDto> generateSummary(@PathVariable UUID appointmentId) {
        UUID userId = getCurrentUserId();
        return ApiResponse.created("Visit summary generated", summaryService.autoGenerateSummary(appointmentId, userId));
    }

    @GetMapping("/appointment/{appointmentId}")
    @PreAuthorize("hasAuthority('VISIT_SUMMARY_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<VisitSummaryDto> getByAppointment(@PathVariable UUID appointmentId) {
        return ApiResponse.success(summaryService.getByAppointment(appointmentId));
    }

    @GetMapping("/patient/{patientId}")
    @PreAuthorize("hasAuthority('VISIT_SUMMARY_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<List<VisitSummaryDto>> getByPatient(@PathVariable UUID patientId) {
        return ApiResponse.success(summaryService.getByPatient(patientId));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('VISIT_SUMMARY_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<VisitSummaryDto> updateSummary(@PathVariable UUID id,
                                                       @Valid @RequestBody CreateVisitSummaryRequest request) {
        return ApiResponse.success("Visit summary updated", summaryService.updateSummary(id, request));
    }

    @PutMapping("/{id}/sign")
    @PreAuthorize("hasAuthority('VISIT_SUMMARY_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<VisitSummaryDto> signSummary(@PathVariable UUID id) {
        return ApiResponse.success("Visit summary signed", summaryService.signSummary(id));
    }

    @GetMapping("/{id}/pdf")
    @PreAuthorize("hasAuthority('VISIT_SUMMARY_VIEW') or hasRole('SUPER_ADMIN')")
    public ResponseEntity<byte[]> downloadPdf(@PathVariable UUID id) {
        byte[] pdfBytes = summaryService.generatePdf(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=visit-summary-" + id + ".pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdfBytes);
    }

    private UUID getCurrentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof CustomUserDetails) {
            return ((CustomUserDetails) auth.getPrincipal()).getId();
        }
        return null;
    }
}
