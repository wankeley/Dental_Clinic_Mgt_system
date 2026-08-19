package com.dentaflow.service;


import com.dentaflow.domain.inventory.InventoryBatch;
import com.dentaflow.domain.inventory.ProcedureSupplyMapping;
import com.dentaflow.repository.InventoryBatchRepository;
import com.dentaflow.repository.ProcedureSupplyMappingRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class ClinicalConsumptionService {

    private final ProcedureSupplyMappingRepository mappingRepository;
    private final InventoryBatchRepository batchRepository;
    private final InventoryService inventoryService;



    /**
     * Called when an invoice is generated for a procedure.
     * DEPRECATED: This used the old auto-deduct logic.
     */
    @Transactional
    @Deprecated
    public void autoConsumeForProcedureCode(String procedureCode, UUID performedById, String notes) {
        // Implementation remains same for legacy support if needed, but we prefer consumeManualList
        List<ProcedureSupplyMapping> mappings = mappingRepository.findByProcedureCodeIgnoreCase(procedureCode);
        // ... (existing code)
        for (ProcedureSupplyMapping mapping : mappings) {
            consumeExplicit(mapping.getInventoryItem().getId(), mapping.getDefaultQuantityConsumed(), performedById, notes);
        }
    }

    /**
     * Deduct stock based on a manually verified list from the Billing UI.
     */
    @Transactional
    public void consumeManualList(List<com.dentaflow.dto.InventoryDeductionRequest> requests, UUID performedById, String notes) {
        if (requests == null) return;
        for (var req : requests) {
            consumeExplicit(req.getInventoryItemId(), req.getQuantity(), performedById, notes);
        }
    }

    private void consumeExplicit(UUID itemId, int quantityToConsume, UUID performedById, String notes) {
        // FIFO retrieval: Ordered by Expiry Date ASC, then createdDate ASC
        // If locationId is null, use global FIFO (ignore storage location)
        List<InventoryBatch> activeFifoBatches = batchRepository.findAllFifoBatchesForConsumption(itemId);

        for (InventoryBatch batch : activeFifoBatches) {
            if (quantityToConsume == 0) break;

            int batchAvailable = batch.getCurrentQuantity();
            int deductAmount = Math.min(batchAvailable, quantityToConsume);

            log.info("Deducting {} of Item ID {} from Batch {}", deductAmount, itemId, batch.getBatchNumber());

            inventoryService.deductStock(
                    batch.getId(),
                    deductAmount,
                    null, // Reason is null because it's standard CONSUMED
                    performedById,
                    notes
            );

            quantityToConsume -= deductAmount;
        }

        if (quantityToConsume > 0) {
            log.warn("Stock deduction failed to fully satisfy requirement! Short by {} for Item ID {}", quantityToConsume, itemId);
        }
    }
}
