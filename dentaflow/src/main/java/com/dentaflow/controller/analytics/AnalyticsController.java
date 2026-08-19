package com.dentaflow.controller.analytics;

import com.dentaflow.dto.ApiResponse;
import com.dentaflow.dto.analytics.ClinicKpiReport;
import com.dentaflow.service.analytics.AnalyticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/analytics")
@RequiredArgsConstructor
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    @GetMapping("/dashboard/kpi")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<ClinicKpiReport> getDashboardKpis(
            @RequestParam(value = "dateRange", defaultValue = "LAST_30_DAYS") String dateRange) {
        return ApiResponse.success(analyticsService.generateDashboardKpis(dateRange));
    }
}
