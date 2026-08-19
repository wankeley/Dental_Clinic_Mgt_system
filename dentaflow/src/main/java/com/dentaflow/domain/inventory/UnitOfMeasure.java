package com.dentaflow.domain.inventory;

import com.dentaflow.domain.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.*;

@Entity
@Table(name = "units_of_measure")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UnitOfMeasure extends BaseEntity {

    @NotBlank
    @Column(nullable = false, unique = true, length = 50)
    private String name; // e.g., "BOX", "PACK", "PIECE", "BOTTLE"

    @Min(1)
    @Column(nullable = false)
    @Builder.Default
    private int baseConversionMultiplier = 1; // e.g., 1 BOX = 50 base pieces
}
