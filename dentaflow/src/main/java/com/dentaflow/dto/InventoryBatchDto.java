package com.dentaflow.dto;

import com.dentaflow.domain.inventory.InventoryBatch;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;
import java.util.UUID;

@Data
@Builder
public class InventoryBatchDto {
    private UUID id;
    private UUID inventoryItemId;
    private String itemName;

    private String supplierName;
    private String batchNumber;
    private LocalDate expiryDate;
    private int currentQuantity;
    private String unitOfMeasure;
    
    private boolean isExpiringSoon;

    public static InventoryBatchDto fromEntity(InventoryBatch batch) {
        return InventoryBatchDto.builder()
                .id(batch.getId())
                .inventoryItemId(batch.getInventoryItem().getId())
                .itemName(batch.getInventoryItem().getName())

                .supplierName(batch.getSupplier() != null ? batch.getSupplier().getName() : null)
                .batchNumber(batch.getBatchNumber())
                .expiryDate(batch.getExpiryDate())
                .currentQuantity(batch.getCurrentQuantity())
                .unitOfMeasure(batch.getUnitOfMeasure().getName())
                .isExpiringSoon(batch.getExpiryDate() != null && batch.getExpiryDate().isBefore(LocalDate.now().plusDays(30)))
                .build();
    }
}
