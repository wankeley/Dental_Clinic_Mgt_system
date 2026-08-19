package com.dentaflow.service.billing;

import com.dentaflow.domain.billing.ProcedureCatalog;
import com.dentaflow.dto.billing.ProcedureCatalogDTO;
import com.dentaflow.repository.billing.ProcedureCatalogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProcedureCatalogService {
    private final com.dentaflow.repository.billing.ProcedureCatalogRepository repository;
    private final com.dentaflow.repository.ProcedureSupplyMappingRepository mappingRepository;
    private final com.dentaflow.repository.InventoryItemRepository itemRepository;


    @Transactional(readOnly = true)
    public List<ProcedureCatalogDTO> getAllProcedures(boolean activeOnly) {
        List<ProcedureCatalog> procedures = activeOnly ? repository.findByActiveTrue() : repository.findAll();
        return procedures.stream().map(this::mapToDTO).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public ProcedureCatalogDTO getProcedureById(UUID id) {
        ProcedureCatalog procedure = repository.findById(id)
                .orElseThrow(() -> new RuntimeException("Procedure not found"));
        return mapToDTO(procedure);
    }

    @Transactional
    public ProcedureCatalogDTO createProcedure(ProcedureCatalogDTO dto) {
        if (repository.findByNameIgnoreCase(dto.getName()).isPresent()) {
            throw new RuntimeException("Procedure name already exists: " + dto.getName());
        }

        ProcedureCatalog catalog = ProcedureCatalog.builder()
                .name(dto.getName())
                .defaultPrice(dto.getDefaultPrice())
                .active(dto.isActive())
                .build();

        ProcedureCatalog saved = repository.save(catalog);
        if (dto.getSupplyMappings() != null) {
            saveMappings(saved.getName(), dto.getSupplyMappings());
        }
        return mapToDTO(saved);
    }

    @Transactional
    public ProcedureCatalogDTO updateProcedure(UUID id, ProcedureCatalogDTO dto) {
        ProcedureCatalog catalog = repository.findById(id)
                .orElseThrow(() -> new RuntimeException("Procedure not found"));

        if (!catalog.getName().equalsIgnoreCase(dto.getName()) && repository.findByNameIgnoreCase(dto.getName()).isPresent()) {
            throw new RuntimeException("Procedure name already exists: " + dto.getName());
        }

        String previousName = catalog.getName();
        catalog.setName(dto.getName());
        catalog.setDefaultPrice(dto.getDefaultPrice());
        catalog.setActive(dto.isActive());

        ProcedureCatalog saved = repository.save(catalog);
        if (dto.getSupplyMappings() != null) {
            // Delete old mappings first when the procedure identifier changed
            List<com.dentaflow.domain.inventory.ProcedureSupplyMapping> old = mappingRepository.findByProcedureCodeIgnoreCase(previousName);
            mappingRepository.deleteAll(old);
            saveMappings(saved.getName(), dto.getSupplyMappings());
        }
        return mapToDTO(saved);
    }

    @Transactional
    public void deleteProcedure(UUID id) {
        ProcedureCatalog catalog = repository.findById(id)
                .orElseThrow(() -> new RuntimeException("Procedure not found"));
        catalog.setActive(false);
        repository.save(catalog);
    }

    private void saveMappings(String procedureCode, List<com.dentaflow.dto.inventory.ProcedureSupplyMappingDTO> dtos) {
        for (var mDto : dtos) {
            var item = itemRepository.findById(mDto.getInventoryItemId())
                    .orElseThrow(() -> new RuntimeException("Inventory Item " + mDto.getInventoryItemId() + " not found"));
            


            var mapping = com.dentaflow.domain.inventory.ProcedureSupplyMapping.builder()
                    .procedureCode(procedureCode)
                    .inventoryItem(item)
                    .defaultQuantityConsumed(mDto.getDefaultQuantityConsumed())
                    .build();
            mappingRepository.save(mapping);
        }
    }

    private ProcedureCatalogDTO mapToDTO(ProcedureCatalog entity) {
        ProcedureCatalogDTO dto = ProcedureCatalogDTO.builder()
                .id(entity.getId())
                .name(entity.getName())
                .defaultPrice(entity.getDefaultPrice())
                .active(entity.isActive())
                .build();

        List<com.dentaflow.domain.inventory.ProcedureSupplyMapping> mappings = mappingRepository.findByProcedureCodeIgnoreCase(entity.getName());
        dto.setSupplyMappings(mappings.stream().map(m -> com.dentaflow.dto.inventory.ProcedureSupplyMappingDTO.builder()
                .id(m.getId())
                .procedureCode(m.getProcedureCode())
                .inventoryItemId(m.getInventoryItem().getId())
                .inventoryItemName(m.getInventoryItem().getName())
                .defaultQuantityConsumed(m.getDefaultQuantityConsumed())

                .build()).collect(Collectors.toList()));
        
        return dto;
    }
}
