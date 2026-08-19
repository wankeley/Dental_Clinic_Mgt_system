package com.dentaflow.service;

import com.dentaflow.audit.AuditLogService;
import com.dentaflow.domain.inventory.*;
import com.dentaflow.domain.notification.Notification;
import com.dentaflow.domain.user.User;
import com.dentaflow.dto.CreateInventoryItemRequest;
import com.dentaflow.dto.InventoryItemDto;
import com.dentaflow.dto.InventoryStatsDto;
import com.dentaflow.exception.BadRequestException;
import com.dentaflow.exception.ResourceNotFoundException;
import com.dentaflow.repository.*;
import com.dentaflow.security.RbacUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class InventoryService {

    private final InventoryBatchRepository batchRepository;
    private final InventoryItemRepository itemRepository;
    private final InventoryTransactionRepository transactionRepository;

    private final UnitOfMeasureRepository unitOfMeasureRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;
    private final RbacUtils rbacUtils;

    @Transactional
    public void deductStock(UUID batchId, int quantity, InventoryTransaction.AdjustmentReason reason, UUID userId, String notes) {
        if (quantity <= 0) throw new BadRequestException("Quantity must be positive");

        InventoryBatch batch = batchRepository.findById(batchId)
                .orElseThrow(() -> new ResourceNotFoundException("InventoryBatch", "id", batchId));

        if (batch.getCurrentQuantity() < quantity) {
            throw new BadRequestException("Insufficient stock in batch " + batch.getBatchNumber());
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));

        batch.setCurrentQuantity(batch.getCurrentQuantity() - quantity);
        batch = batchRepository.save(batch);

        InventoryTransaction transaction = InventoryTransaction.builder()
                .inventoryBatch(batch)
                .performedBy(user)
                .type(reason == null ? InventoryTransaction.TransactionType.CONSUMED : InventoryTransaction.TransactionType.ADJUSTMENT)
                .quantityChanged(-quantity)
                .reason(reason)
                .notes(notes)
                .build();
        transactionRepository.save(transaction);

        auditLogService.log("INVENTORY_DEDUCTED", "InventoryBatch", batch.getId().toString(),
                "Reduced " + quantity + " from " + batch.getInventoryItem().getName());

        checkReorderThreshold(batch.getInventoryItem());
    }

    private void checkReorderThreshold(InventoryItem item) {
        Integer totalStock = batchRepository.sumTotalStockByItemId(item.getId());
        if (totalStock == null) totalStock = 0;

        if (totalStock <= item.getReorderThreshold()) {
            notificationService.sendToAdmins(
                    "Low Stock Alert: " + item.getName(),
                    "Global stock has fallen to " + totalStock + " (Threshold: " + item.getReorderThreshold() + "). Please reorder soon.",
                    Notification.Type.LOW_STOCK_ALERT,
                    "/inventory/items/" + item.getId()
            );
        }
    }

    // ===== New CRUD Methods for Frontend =====

    private User getCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getPrincipal())) {
            String username = auth.getName();
            return userRepository.findByUsernameAndDeletedAtIsNull(username)
                    .orElseThrow(() -> new ResourceNotFoundException("User", "username", username));
        }
        return null;
    }

    public List<InventoryItemDto> getAllItems(InventoryItem.Category category, String search) {
        List<InventoryItem> items;

        if (search != null && !search.trim().isEmpty()) {
            items = itemRepository.searchByName(search);
        } else if (category != null) {
            items = itemRepository.findByCategoryAndDeletedAtIsNullOrderByNameAsc(category);
        } else {
            items = itemRepository.findByDeletedAtIsNullOrderByNameAsc();
        }

        return items.stream()
                .map(item -> {
                    Integer totalStock = batchRepository.sumTotalStockByItemId(item.getId());
                    if (totalStock == null) totalStock = 0;
                    return InventoryItemDto.fromEntity(item, totalStock);
                })
                .collect(Collectors.toList());
    }

    public InventoryStatsDto getInventoryStats() {
        // Count items below reorder threshold
        List<InventoryItem> allItems = itemRepository.findByDeletedAtIsNullOrderByNameAsc();
        int criticalLowCount = 0;
        for (InventoryItem item : allItems) {
            Integer totalStock = batchRepository.sumTotalStockByItemId(item.getId());
            if (totalStock == null) totalStock = 0;
            if (totalStock <= item.getReorderThreshold()) {
                criticalLowCount++;
            }
        }

        // Count batches expiring within 30 days
        LocalDate thirtyDaysFromNow = LocalDate.now().plusDays(30);
        long expiringIn30Days = batchRepository.countExpiringBatches(thirtyDaysFromNow);

        // Total items tracked
        long totalItemsTracked = itemRepository.countByDeletedAtIsNull();

        return InventoryStatsDto.builder()
                .criticalLowCount(criticalLowCount)
                .expiringIn30Days(expiringIn30Days)
                .totalItemsTracked(totalItemsTracked)
                .build();
    }

    @Transactional
    public InventoryItemDto createItem(CreateInventoryItemRequest request) {
        // Validate Name is unique (case-insensitive)
        if (itemRepository.existsByNameIgnoreCase(request.getName())) {
            throw new BadRequestException("Item with this name already exists: " + request.getName());
        }

        // Create the item
        InventoryItem item = InventoryItem.builder()
                .name(request.getName())
                .description(request.getDescription())
                .category(request.getCategory())
                .reorderThreshold(request.getReorderThreshold())
                .build();
        item = itemRepository.save(item);

        int totalStock = 0;

        // Create initial batch if initialQuantity is provided
        if (request.getInitialQuantity() != null && request.getInitialQuantity() > 0) {


            UnitOfMeasure uom;
            if (request.getUnitOfMeasureId() != null) {
                uom = unitOfMeasureRepository.findById(request.getUnitOfMeasureId()).orElse(null);
            } else {
                java.util.List<UnitOfMeasure> uoms = unitOfMeasureRepository.findAll();
                uom = uoms.isEmpty() ? null : uoms.get(0);
            }

            if (uom == null) {
                uom = UnitOfMeasure.builder()
                        .name("PACK")
                        .baseConversionMultiplier(1)
                        .build();
                uom = unitOfMeasureRepository.save(uom);
            }

            InventoryBatch batch = InventoryBatch.builder()
                    .inventoryItem(item)

                    .batchNumber("BATCH-" + System.currentTimeMillis())
                    .expiryDate(request.getExpiryDate())
                    .currentQuantity(request.getInitialQuantity())
                    .unitOfMeasure(uom)
                    .build();
            batch = batchRepository.save(batch);

            // Create IN_STOCK transaction
            InventoryTransaction transaction = InventoryTransaction.builder()
                    .inventoryBatch(batch)
                    .performedBy(getCurrentUser())
                    .type(InventoryTransaction.TransactionType.IN_STOCK)
                    .quantityChanged(request.getInitialQuantity())
                    .notes("Initial stock for new item")
                    .build();
            transactionRepository.save(transaction);

            totalStock = request.getInitialQuantity();
            auditLogService.log("INVENTORY_CREATED", "InventoryItem", item.getId().toString(),
                    "Created new item: " + item.getName() + " with initial stock: " + totalStock);
        }

        return InventoryItemDto.fromEntity(item, totalStock);
    }

    @Transactional
    public InventoryItemDto updateItem(UUID id, CreateInventoryItemRequest request) {
        InventoryItem item = itemRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("InventoryItem", "id", id));

        item.setName(request.getName());
        item.setDescription(request.getDescription());
        item.setCategory(request.getCategory());
        item.setReorderThreshold(request.getReorderThreshold());
        item = itemRepository.save(item);

        Integer totalStock = batchRepository.sumTotalStockByItemId(item.getId());
        if (totalStock == null) totalStock = 0;

        auditLogService.log("INVENTORY_UPDATED", "InventoryItem", item.getId().toString(),
                "Updated item: " + item.getName());

        return InventoryItemDto.fromEntity(item, totalStock);
    }

    @Transactional
    public void adjustStock(UUID itemId, int quantityDelta, InventoryTransaction.AdjustmentReason reason, String notes) {
        InventoryItem item = itemRepository.findById(itemId)
                .orElseThrow(() -> new ResourceNotFoundException("InventoryItem", "id", itemId));



        if (quantityDelta > 0) {
            // Adding stock: add to first available batch across all locations
            List<InventoryBatch> availableBatches = batchRepository.findAllFifoBatchesForConsumption(itemId);

            if (availableBatches.isEmpty()) {
                // Create new batch
                java.util.List<UnitOfMeasure> uoms = unitOfMeasureRepository.findAll();
                UnitOfMeasure defaultUom = uoms.isEmpty() ? null : uoms.get(0);
                if (defaultUom == null) {
                    defaultUom = UnitOfMeasure.builder()
                            .name("PACK")
                            .baseConversionMultiplier(1)
                            .build();
                    defaultUom = unitOfMeasureRepository.save(defaultUom);
                }

                InventoryBatch batch = InventoryBatch.builder()
                        .inventoryItem(item)

                        .batchNumber("BATCH-" + System.currentTimeMillis())
                        .currentQuantity(quantityDelta)
                        .unitOfMeasure(defaultUom)
                        .build();
                batch = batchRepository.save(batch);

                InventoryTransaction transaction = InventoryTransaction.builder()
                        .inventoryBatch(batch)
                        .performedBy(getCurrentUser())
                        .type(InventoryTransaction.TransactionType.IN_STOCK)
                        .quantityChanged(quantityDelta)
                        .notes(notes)
                        .build();
                transactionRepository.save(transaction);
            } else {
                // Add to first batch
                InventoryBatch batch = availableBatches.get(0);
                batch.setCurrentQuantity(batch.getCurrentQuantity() + quantityDelta);
                batchRepository.save(batch);

                InventoryTransaction transaction = InventoryTransaction.builder()
                        .inventoryBatch(batch)
                        .performedBy(getCurrentUser())
                        .type(InventoryTransaction.TransactionType.IN_STOCK)
                        .quantityChanged(quantityDelta)
                        .notes(notes)
                        .build();
                transactionRepository.save(transaction);
            }
        } else if (quantityDelta < 0) {
            // Removing stock: global FIFO consumption irrespective of location
            List<InventoryBatch> fifoBatches = batchRepository.findAllFifoBatchesForConsumption(itemId);
            int remainingToDeduct = Math.abs(quantityDelta);

            for (InventoryBatch batch : fifoBatches) {
                if (remainingToDeduct == 0) break;

                int deductAmount = Math.min(batch.getCurrentQuantity(), remainingToDeduct);
                batch.setCurrentQuantity(batch.getCurrentQuantity() - deductAmount);
                batchRepository.save(batch);

                InventoryTransaction transaction = InventoryTransaction.builder()
                        .inventoryBatch(batch)
                        .performedBy(getCurrentUser())
                        .type(reason == null ? InventoryTransaction.TransactionType.CONSUMED : InventoryTransaction.TransactionType.ADJUSTMENT)
                        .quantityChanged(-deductAmount)
                        .reason(reason)
                        .notes(notes)
                        .build();
                transactionRepository.save(transaction);

                remainingToDeduct -= deductAmount;
            }

            if (remainingToDeduct > 0) {
                throw new BadRequestException("Insufficient stock to deduct. Short by " + remainingToDeduct);
            }
        }

        checkReorderThreshold(item);
        auditLogService.log("INVENTORY_ADJUSTED", "InventoryItem", item.getId().toString(),
                "Adjusted stock by " + quantityDelta + ": " + item.getName());
    }

    @Transactional
    public void deleteItem(UUID id) {
        InventoryItem item = itemRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("InventoryItem", "id", id));

        item.setDeletedAt(LocalDateTime.now());
        itemRepository.save(item);

        auditLogService.log("INVENTORY_DELETED", "InventoryItem", item.getId().toString(),
                "Deleted item: " + item.getName());
    }

    @Transactional(readOnly = true)
    public List<Object[]> getMonthlyConsumptionCosts(LocalDate from, LocalDate to) {
        // Get all CONSUMED transactions in the date range
        LocalDate startDate = from != null ? from : YearMonth.now().minusMonths(1).atDay(1);
        LocalDate endDate = to != null ? to : YearMonth.now().atEndOfMonth();

        List<InventoryTransaction> consumedTransactions = transactionRepository
                .findByTransactionDateBetweenAndType(startDate.atStartOfDay(), endDate.atTime(23, 59, 59),
                        InventoryTransaction.TransactionType.CONSUMED);

        // Group by item category and calculate total cost
        Map<String, BigDecimal> categoryCosts = consumedTransactions.stream()
                .collect(Collectors.groupingBy(
                        t -> t.getInventoryBatch().getInventoryItem().getCategory().name(),
                        Collectors.mapping(
                                t -> {
                                    BigDecimal unitCost = t.getInventoryBatch().getInventoryItem().getUnitCost();
                                    int quantity = Math.abs(t.getQuantityChanged());
                                    return unitCost != null ? unitCost.multiply(BigDecimal.valueOf(quantity)) : BigDecimal.ZERO;
                                },
                                Collectors.reducing(BigDecimal.ZERO, BigDecimal::add)
                        )
                ));

        // Convert to List<Object[]> format for compatibility with expense summary
        return categoryCosts.entrySet().stream()
                .map(e -> new Object[]{e.getKey(), e.getValue()})
                .collect(Collectors.toList());
    }
}
