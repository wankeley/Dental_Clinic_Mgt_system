package com.dentaflow.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InventoryDeductionRequest {
    private UUID inventoryItemId;
    private String inventoryItemName; // Useful for logging or validation errors
    private int quantity;

    private String procedureCode; // Optional: which procedure triggered this
}
