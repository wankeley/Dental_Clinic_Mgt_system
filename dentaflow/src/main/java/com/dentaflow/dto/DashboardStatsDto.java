package com.dentaflow.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DashboardStatsDto {
    private long totalPatients;
    private long newPatientsThisMonth;
    private long noShowsLast30Days;
    private int noShowRate;
    private long pendingApprovalCount;
    private int completionRate;
    private long completedToday;
}
