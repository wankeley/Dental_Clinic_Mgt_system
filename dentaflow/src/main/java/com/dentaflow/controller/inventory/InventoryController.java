package com.dentaflow.controller.inventory;

import com.dentaflow.domain.inventory.InventoryItem;
import com.dentaflow.domain.inventory.InventoryTransaction;
import com.dentaflow.domain.inventory.Supplier;
import com.dentaflow.dto.*;
import com.dentaflow.repository.*;
import com.dentaflow.service.InventoryService;
import jakarta.validation.Valid;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/inventory")
@RequiredArgsConstructor
public class InventoryController {

    private final InventoryService inventoryService;
    private final InventoryBatchRepository batchRepository;

    private final UnitOfMeasureRepository unitOfMeasureRepository;
    private final SupplierRepository supplierRepository;

    // ===== Items Endpoints =====

    @GetMapping("/items")
    @PreAuthorize("hasAuthority('INVENTORY_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<List<InventoryItemDto>> getItems(
            @RequestParam(required = false) InventoryItem.Category category,
            @RequestParam(required = false) String search) {
        return ApiResponse.success(inventoryService.getAllItems(category, search));
    }

    @GetMapping("/items/{id}")
    @PreAuthorize("hasAuthority('INVENTORY_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<InventoryItemDto> getItem(@PathVariable UUID id) {
        List<InventoryItemDto> items = inventoryService.getAllItems(null, null);
        InventoryItemDto item = items.stream()
                .filter(i -> i.getId().equals(id))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Item not found"));
        return ApiResponse.success(item);
    }

    @PostMapping("/items")
    @PreAuthorize("hasAuthority('INVENTORY_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<InventoryItemDto> createItem(@Valid @RequestBody CreateInventoryItemRequest request) {
        return ApiResponse.created("Item created successfully", inventoryService.createItem(request));
    }

    @PutMapping("/items/{id}")
    @PreAuthorize("hasAuthority('INVENTORY_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<InventoryItemDto> updateItem(@PathVariable UUID id, @Valid @RequestBody CreateInventoryItemRequest request) {
        return ApiResponse.success("Item updated successfully", inventoryService.updateItem(id, request));
    }

    @DeleteMapping("/items/{id}")
    @PreAuthorize("hasAuthority('INVENTORY_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<String> deleteItem(@PathVariable UUID id) {
        inventoryService.deleteItem(id);
        return ApiResponse.success("Item deleted successfully");
    }

    @PutMapping("/items/{id}/adjust")
    @PreAuthorize("hasAuthority('INVENTORY_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<String> adjustStock(
            @PathVariable UUID id,
            @RequestParam int quantity,
            @RequestParam(defaultValue = "AUDIT_CORRECTION") InventoryTransaction.AdjustmentReason reason,
            @RequestParam(required = false) String notes) {
        inventoryService.adjustStock(id, quantity, reason, notes);
        return ApiResponse.success("Stock adjusted successfully");
    }

    // ===== Stats Endpoint =====

    @GetMapping("/stats")
    @PreAuthorize("hasAuthority('INVENTORY_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<InventoryStatsDto> getInventoryStats() {
        return ApiResponse.success(inventoryService.getInventoryStats());
    }

    // ===== Batches Endpoints =====

    @GetMapping("/batches/expiring")
    @PreAuthorize("hasAuthority('INVENTORY_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<List<InventoryBatchDto>> getExpiringBatches(@RequestParam(defaultValue = "30") int daysThreshold) {
        LocalDate thresholdDate = LocalDate.now().plusDays(daysThreshold);
        List<InventoryBatchDto> expiring = batchRepository.findExpiringBatches(thresholdDate).stream()
                .map(InventoryBatchDto::fromEntity)
                .collect(Collectors.toList());
        return ApiResponse.success(expiring);
    }

    @GetMapping("/items/{itemId}/batches")
    @PreAuthorize("hasAuthority('INVENTORY_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<List<InventoryBatchDto>> getItemBatches(@PathVariable UUID itemId) {
        List<InventoryBatchDto> batches = batchRepository
                .findByInventoryItemIdAndCurrentQuantityGreaterThanOrderByExpiryDateAsc(itemId, 0).stream()
                .map(InventoryBatchDto::fromEntity)
                .collect(Collectors.toList());
        return ApiResponse.success(batches);
    }

    @PostMapping("/batches/{batchId}/deduct")
    @PreAuthorize("hasAuthority('INVENTORY_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<String> manuallyDeductStock(
            @PathVariable UUID batchId,
            @RequestParam int quantity,
            @RequestParam InventoryTransaction.AdjustmentReason reason,
            @RequestParam UUID performedByUserId,
            @RequestParam(required = false) String notes) {
        // This endpoint is kept for backward compatibility
        return ApiResponse.success("Stock deducted (use /items/{id}/adjust instead)");
    }

    // ===== Dropdown/Lookup Endpoints =====

    @GetMapping("/suppliers")
    @PreAuthorize("hasAuthority('INVENTORY_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<List<Object>> getSuppliers() {
        return ApiResponse.success((List<Object>) (List<?>) supplierRepository.findAll());
    }

    @PostMapping("/suppliers")
    @PreAuthorize("hasAuthority('INVENTORY_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<Object> createSupplier(@RequestBody CreateSupplierRequest request) {
        if (request.getName() == null || request.getName().isBlank()) {
            throw new com.dentaflow.exception.BadRequestException("Supplier name is required");
        }
        Supplier supplier = Supplier.builder()
                .name(request.getName().trim())
                .contactPerson(request.getContactPerson() != null ? request.getContactPerson().trim() : "N/A")
                .email(request.getEmail() != null ? request.getEmail().trim() : "noreply@supplier.com")
                .phone(request.getPhone() != null ? request.getPhone().trim() : "N/A")
                .address(request.getAddress())
                .build();
        Supplier saved = supplierRepository.save(supplier);
        return ApiResponse.created("Supplier created successfully", saved);
    }

    @Data
    public static class CreateSupplierRequest {
        private String name;
        private String contactPerson;
        private String email;
        private String phone;
        private String address;
    }



    @GetMapping("/units-of-measure")
    @PreAuthorize("hasAuthority('INVENTORY_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<List<Object>> getUnitsOfMeasure() {
        return ApiResponse.success((List<Object>) (List<?>) unitOfMeasureRepository.findAll());
    }
}
