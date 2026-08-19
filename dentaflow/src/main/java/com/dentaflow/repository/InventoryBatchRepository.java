package com.dentaflow.repository;

import com.dentaflow.domain.inventory.InventoryBatch;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Repository
public interface InventoryBatchRepository extends JpaRepository<InventoryBatch, UUID> {
    
    // Finds active batches summing up the total available quantity across a single master item
    @Query("SELECT SUM(b.currentQuantity) FROM InventoryBatch b WHERE b.inventoryItem.id = :itemId AND b.currentQuantity > 0")
    Integer sumTotalStockByItemId(@Param("itemId") UUID itemId);

    // AI/Admin helper: Find batches expiring within X days
    @Query("SELECT b FROM InventoryBatch b WHERE b.expiryDate IS NOT NULL AND b.expiryDate <= :thresholdDate AND b.currentQuantity > 0 ORDER BY b.expiryDate ASC")
    List<InventoryBatch> findExpiringBatches(@Param("thresholdDate") LocalDate thresholdDate);


    // Global FIFO Consumption strategy ignoring storage location entirely
    @Query("SELECT b FROM InventoryBatch b WHERE b.inventoryItem.id = :itemId AND b.currentQuantity > 0 AND (b.expiryDate IS NULL OR b.expiryDate >= CURRENT_DATE) ORDER BY b.expiryDate ASC, b.createdAt ASC")
    List<InventoryBatch> findAllFifoBatchesForConsumption(@Param("itemId") UUID itemId);
    
    // Count expiring batches (for stat card — batches expiring within 30 days)
    @Query("SELECT COUNT(b) FROM InventoryBatch b WHERE b.expiryDate IS NOT NULL AND b.expiryDate <= :threshold AND b.currentQuantity > 0")
    long countExpiringBatches(@Param("threshold") LocalDate threshold);
    
    // Find batches for a specific item (for item detail / batch drill-down)
    List<InventoryBatch> findByInventoryItemIdAndCurrentQuantityGreaterThanOrderByExpiryDateAsc(UUID itemId, int minQty);
}
