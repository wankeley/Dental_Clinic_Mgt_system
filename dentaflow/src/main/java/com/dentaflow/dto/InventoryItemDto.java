package com.dentaflow.dto;

import com.dentaflow.domain.inventory.InventoryItem;
import lombok.Builder;
import lombok.Data;

import java.util.UUID;

@Data
@Builder
public class InventoryItemDto {
    private UUID id;
    private String name;
    private String description;
    private InventoryItem.Category category;
    private int reorderThreshold;

    // Derived Aggregated Fields
    private int sumTotalStock;
    private boolean isLowStock;

    public static InventoryItemDto fromEntity(InventoryItem item, int sumTotalStock) {
        return InventoryItemDto.builder()
                .id(item.getId())
                .name(item.getName())
                .description(item.getDescription())
                .category(item.getCategory())
                .reorderThreshold(item.getReorderThreshold())
                .sumTotalStock(sumTotalStock)
                .isLowStock(sumTotalStock <= item.getReorderThreshold())
                .build();
    }
}
