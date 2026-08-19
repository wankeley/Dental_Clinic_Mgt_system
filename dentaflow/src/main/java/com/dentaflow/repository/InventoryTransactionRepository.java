package com.dentaflow.repository;

import com.dentaflow.domain.inventory.InventoryTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Repository
public interface InventoryTransactionRepository extends JpaRepository<InventoryTransaction, UUID> {
    List<InventoryTransaction> findByInventoryBatchIdOrderByTransactionDateDesc(UUID batchId);

    @Query("SELECT t FROM InventoryTransaction t WHERE t.inventoryBatch.inventoryItem.id = :itemId " +
           "AND t.type = 'CONSUMED' AND t.transactionDate >= :startDate ORDER BY t.transactionDate DESC")
    List<InventoryTransaction> findConsumedTransactionsByItemAndDateRange(
            @Param("itemId") UUID itemId, @Param("startDate") LocalDateTime startDate);

    @Query("SELECT t FROM InventoryTransaction t WHERE t.transactionDate BETWEEN :startDate AND :endDate " +
           "AND t.type = :type")
    List<InventoryTransaction> findByTransactionDateBetweenAndType(
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate,
            @Param("type") InventoryTransaction.TransactionType type);
}
