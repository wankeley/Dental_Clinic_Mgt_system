package com.dentaflow.dto.inventory;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProcedureSupplyMappingDTO {
    private UUID id;
    private String procedureCode;
    private UUID inventoryItemId;
    private String inventoryItemName;
    private int defaultQuantityConsumed;
}
