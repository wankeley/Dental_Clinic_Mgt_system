package com.dentaflow.controller.analytics;

import com.dentaflow.domain.appointment.Appointment;
import com.dentaflow.dto.ApiResponse;
import com.dentaflow.dto.analytics.AiRecommendation;
import com.dentaflow.service.analytics.AiClinicalDiagnosticEngine;
import com.dentaflow.service.analytics.AiPredictiveRestockingEngine;
import com.dentaflow.service.analytics.AiSchedulingEngine;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

// @RestController
// @RequestMapping("/api/ai")
@RequiredArgsConstructor
public class AiController {

    private final AiClinicalDiagnosticEngine clinicalDiagnosticEngine;
    private final AiPredictiveRestockingEngine predictiveRestockingEngine;
    private final AiSchedulingEngine schedulingEngine;

    @PostMapping("/clinical/analyze-note")
    @PreAuthorize("hasAuthority('CLINICAL_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<List<AiRecommendation>> analyzeClinicalNote(@RequestBody String noteText) {
        return ApiResponse.success("Clinical text analyzed successfully", clinicalDiagnosticEngine.analyzeNoteText(noteText));
    }

    @GetMapping("/inventory/predict-stockouts")
    @PreAuthorize("hasAuthority('INVENTORY_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<List<AiRecommendation>> predictStockouts() {
        return ApiResponse.success("Supply exhaustion analysis complete", predictiveRestockingEngine.predictStockouts());
    }

    @GetMapping("/scheduling/suggest-slots")
    @PreAuthorize("hasAuthority('APPOINTMENT_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<List<AiRecommendation>> suggestSlots(@RequestParam Appointment.Priority priority) {
        return ApiResponse.success("Calculated optimal schedule modifications", schedulingEngine.suggestNextBestSlots(priority));
    }
}

