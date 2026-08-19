package com.dentaflow.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BillingStatsDto {
    private BigDecimal monthlyRevenue;
    private BigDecimal monthlyInvoiced;
    private BigDecimal overdueBalance;
    private long draftCount;
    private long sentCount;
    private long claimsPending;
    private BigDecimal totalAccountsReceivable;
    private long readyToBillCount;
    private BigDecimal paidToday;
    private BigDecimal totalAmountGenerated;
}
