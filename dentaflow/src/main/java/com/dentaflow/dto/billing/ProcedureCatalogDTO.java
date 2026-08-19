package com.dentaflow.dto.billing;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProcedureCatalogDTO {
    private UUID id;
    private String name;
    private BigDecimal defaultPrice;
    private boolean active;

    private java.util.List<com.dentaflow.dto.inventory.ProcedureSupplyMappingDTO> supplyMappings;
}
