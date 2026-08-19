package com.dentaflow.dto.analytics;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Data
@Builder
public class ClinicKpiReport {
    private BigDecimal monthlyRevenue;
    private BigDecimal previousMonthRevenue;
    private double revenueGrowthPercentage;
    
    private List<BigDecimal> revenueTrend;
    private List<BigDecimal> categoryRevenue;
    
    private List<String> providerLabels;
    private List<Long> providerCompleted;
    private List<Long> providerPending;
    private List<BigDecimal> providerRevenue;
    
    private int totalActivePatients;
    private int newPatientsThisMonth;
    private double avgPatientsPerDay;
    private int monthlyVisits;
    private Map<String, Integer> dailyVisitBreakdown;
    
    // Derived from Phase 3 & 4
    private double averageTreatmentCompletionDays;
    private double averageTreatmentDurationMinutes; // Added for Phase 5
    private int treatmentsPendingApproval;
    
    // Revenue Detailed Metrics (Phase 5)
    private int proceduresTotal;
    private int xRayCount;
    private int externalXRayCount;
    
    // Clinical & Marketing Demographics (Phase 5)
    private List<String> topDiagnosesLabels;
    private List<Long> topDiagnosesCounts;
    private List<String> topReferralLabels;
    private List<Long> topReferralCounts;
    
    // Derived from Phase 5
    private BigDecimal currentInventoryValuation;
    private int itemsBelowThreshold;
    
    // Derived from Phase 2
    private double thirtyDayNoShowRate;
}
