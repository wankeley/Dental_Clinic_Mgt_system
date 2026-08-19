package com.dentaflow.domain.inventory;

import com.dentaflow.domain.common.BaseEntity;
import jakarta.persistence.*;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.*;

@Entity
@Table(name = "procedure_supply_mappings")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProcedureSupplyMapping extends BaseEntity {

    @NotBlank
    @Column(nullable = false, length = 50)
    private String procedureCode; // Link to CDT procedure code used in invoices and clinical notes

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "inventory_item_id", nullable = false)
    private InventoryItem inventoryItem;

    @Min(1)
    @Column(nullable = false)
    @Builder.Default
    private int defaultQuantityConsumed = 1; // E.g., 1 procedure = 3 packs of composite used

}
