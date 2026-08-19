package com.dentaflow.repository;

import com.dentaflow.domain.inventory.InventoryItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface InventoryItemRepository extends JpaRepository<InventoryItem, UUID> {
    boolean existsByNameIgnoreCase(String name);

    // Find all non-deleted items, ordered by name
    List<InventoryItem> findByDeletedAtIsNullOrderByNameAsc();

    // Find items by category, non-deleted, ordered by name
    List<InventoryItem> findByCategoryAndDeletedAtIsNullOrderByNameAsc(InventoryItem.Category category);

    // Count total tracked items (non-deleted)
    long countByDeletedAtIsNull();

    // Search by name (case-insensitive)
    @Query("SELECT i FROM InventoryItem i WHERE i.deletedAt IS NULL " +
           "AND LOWER(i.name) LIKE LOWER(CONCAT('%', :q, '%')) " +
           "ORDER BY i.name ASC")
    List<InventoryItem> searchByName(@Param("q") String query);
}
