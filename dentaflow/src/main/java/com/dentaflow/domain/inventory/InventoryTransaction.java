package com.dentaflow.domain.inventory;

import com.dentaflow.domain.common.BaseEntity;
import com.dentaflow.domain.user.User;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "inventory_transactions")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InventoryTransaction extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "inventory_batch_id", nullable = false)
    private InventoryBatch inventoryBatch;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "performed_by_user_id", nullable = false)
    private User performedBy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TransactionType type;

    @Column(nullable = false)
    private int quantityChanged; // Negative for consumption/loss, Positive for restock

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private AdjustmentReason reason; // Only used if it's an adjustment, not standard consume

    @NotNull
    @Column(nullable = false)
    @Builder.Default
    private LocalDateTime transactionDate = LocalDateTime.now();

    @Column(columnDefinition = "TEXT")
    private String notes;

    public enum TransactionType {
        IN_STOCK, CONSUMED, ADJUSTMENT, TRANSFER
    }

    public enum AdjustmentReason {
        RECEIVING, CONSUMPTION, DAMAGE, EXPIRED, AUDIT_CORRECTION, THEFT, OTHER
    }
}
