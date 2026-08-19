package com.dentaflow.dto;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class InventoryStatsDto {
    private int criticalLowCount;        // Items below reorder threshold
    private long expiringIn30Days;       // Batches expiring within 30 days
    private long totalItemsTracked;      // Total non-deleted items
}
