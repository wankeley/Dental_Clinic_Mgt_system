package com.dentaflow.repository.billing;

import com.dentaflow.domain.billing.ProcedureCatalog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ProcedureCatalogRepository extends JpaRepository<ProcedureCatalog, UUID> {
    Optional<ProcedureCatalog> findByNameIgnoreCase(String name);
    List<ProcedureCatalog> findByActiveTrue();
}
