package com.dentaflow.repository;

import com.dentaflow.domain.billing.Invoice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface InvoiceRepository extends JpaRepository<Invoice, UUID>, JpaSpecificationExecutor<Invoice> {
    List<Invoice> findByPatientIdOrderByCreatedAtDesc(UUID patientId);
    
    // Auto-generation uses this to check if an invoice has already been sent
    boolean existsByInvoiceNumber(String invoiceNumber);
}
