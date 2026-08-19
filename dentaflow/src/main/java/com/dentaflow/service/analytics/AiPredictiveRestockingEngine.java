package com.dentaflow.service.analytics;

import com.dentaflow.domain.inventory.InventoryItem;
import com.dentaflow.domain.inventory.InventoryTransaction;
import com.dentaflow.dto.analytics.AiRecommendation;
import com.dentaflow.repository.InventoryBatchRepository;
import com.dentaflow.repository.InventoryItemRepository;
import com.dentaflow.repository.InventoryTransactionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

// @Service
@RequiredArgsConstructor
@Slf4j
public class AiPredictiveRestockingEngine {

    private final InventoryItemRepository inventoryItemRepository;
    private final InventoryTransactionRepository transactionRepository;
    private final InventoryBatchRepository batchRepository;

    /**
     * Analyzes all inventory items to identify items at risk of stockout
     * within the next 14 days (2-week shipping buffer).
     * Uses real database queries for 30-day burn rate calculations.
     */
    public List<AiRecommendation> predictStockouts() {
        List<AiRecommendation> predictions = new ArrayList<>();
        
        List<InventoryItem> allItems = inventoryItemRepository.findAll();
        LocalDateTime thirtyDaysAgo = LocalDateTime.now().minusDays(30);

        for (InventoryItem item : allItems) {
            // Get current stock across all batches for this item
            Integer totalStock = batchRepository.sumTotalStockByItemId(item.getId());
            if (totalStock == null || totalStock <= 0) {
                // Report items that are completely out of stock
                if (totalStock != null || item.getReorderThreshold() > 0) {
                    predictions.add(AiRecommendation.builder()
                            .category("INVENTORY")
                            .title("🚨 OUT OF STOCK: " + item.getName())
                            .description(String.format("'%s' has zero stock remaining. Reorder threshold: %d units. Immediate purchase order recommended.",
                                    item.getName(), item.getReorderThreshold()))
                            .suggestedAction("GENERATE_PURCHASE_ORDER")
                            .confidenceScore(0.99)
                            .payload(item.getId())
                            .build());
                }
                continue;
            }

            // Query consumption transactions from the last 30 days
            List<InventoryTransaction> consumedTransactions = 
                transactionRepository.findConsumedTransactionsByItemAndDateRange(item.getId(), thirtyDaysAgo);

            if (consumedTransactions.isEmpty()) {
                continue; // No consumption history, cannot predict
            }

            // Calculate total consumed (quantityChanged is negative)
            double totalConsumed = consumedTransactions.stream()
                    .mapToDouble(t -> Math.abs((double)t.getQuantityChanged()))
                    .sum();

            double dailyBurnRate = totalConsumed / 30.0;
            double daysUntilEmpty = totalStock / dailyBurnRate;

            log.info("AI: Item {} - Current Stock: {}, Daily Burn Rate: {:.2f}, Days Until Empty: {:.1f}",
                    item.getName(), totalStock, dailyBurnRate, daysUntilEmpty);

            // Alert if less than 14 days until empty (2-week shipping buffer)
            if (daysUntilEmpty < 14) {
                predictions.add(AiRecommendation.builder()
                        .category("INVENTORY")
                        .title("⚠️ Predictive Alert: Purchase required soon")
                        .description(String.format("Based on a burn rate of %.1f units/day, '%s' will stock out in %.1f days. " +
                                "Current stock: %d units. Reorder threshold: %d units.",
                                dailyBurnRate, item.getName(), daysUntilEmpty, totalStock, item.getReorderThreshold()))
                        .suggestedAction("GENERATE_PURCHASE_ORDER")
                        .confidenceScore(0.88)
                        .payload(item.getId())
                        .build());
            }
        }

        if (predictions.isEmpty()) {
            log.info("AI: No inventory items at risk of stockout");
            predictions.add(AiRecommendation.builder()
                    .category("INVENTORY")
                    .title("✅ All inventory levels are healthy")
                    .description("No items are predicted to stock out within the next 14 days. All items have sufficient stock based on current burn rates.")
                    .suggestedAction("VIEW_DASHBOARD")
                    .confidenceScore(1.0)
                    .build());
        }

        return predictions;
    }
}

