package com.dentaflow.domain.inventory;

import com.dentaflow.domain.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.*;

import java.math.BigDecimal;

@Entity
@Table(name = "inventory_items")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InventoryItem extends BaseEntity {

    @NotBlank
    @Column(nullable = false, length = 150)
    private String name; // e.g., "Lidocaine 2% with Epinephrine"

    @Column(columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Category category;

    @Min(0)
    @Column(nullable = false)
    @Builder.Default
    private int reorderThreshold = 10; // Trigger alert if global stock falls below this

    @Column(precision = 12, scale = 2)
    private BigDecimal unitCost; // Cost per unit for expense calculation

    public enum Category {
        CONSUMABLE, INSTRUMENT, PPE, OFFICE_SUPPLY, MEDICATION
    }
}
