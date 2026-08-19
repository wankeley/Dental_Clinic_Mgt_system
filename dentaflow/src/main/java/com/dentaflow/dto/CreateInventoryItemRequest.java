package com.dentaflow.dto;

import com.dentaflow.domain.inventory.InventoryItem;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;
import java.util.UUID;

@Data
public class CreateInventoryItemRequest {
    @NotBlank(message = "Item name is required")
    private String name;

    private String description;

    @NotNull(message = "Category is required")
    private InventoryItem.Category category;

    private int reorderThreshold = 10;

    // Optional initial stock
    private Integer initialQuantity;
    private LocalDate expiryDate;
    private UUID storageLocationId;
    private UUID unitOfMeasureId;
}
