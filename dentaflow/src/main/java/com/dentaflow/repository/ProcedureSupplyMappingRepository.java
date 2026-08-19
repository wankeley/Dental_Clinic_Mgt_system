package com.dentaflow.repository;

import com.dentaflow.domain.inventory.ProcedureSupplyMapping;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface ProcedureSupplyMappingRepository extends JpaRepository<ProcedureSupplyMapping, UUID> {
    List<ProcedureSupplyMapping> findByProcedureCodeIgnoreCase(String procedureCode);
}
