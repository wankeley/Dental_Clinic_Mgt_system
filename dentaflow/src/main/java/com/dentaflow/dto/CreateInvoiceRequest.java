package com.dentaflow.dto;

import com.dentaflow.domain.billing.Invoice;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateInvoiceRequest {

    private UUID patientId;

    private UUID appointmentId;     // optional — link to an appointment

    private LocalDate issueDate;
    private LocalDate dueDate;

    private BigDecimal discountAmount;

    private String billingNotes;

    @Builder.Default
    private Invoice.Status status = Invoice.Status.DRAFT;

    private List<LineItemRequest> items;

    private List<InventoryDeductionRequest> inventoryDeductions;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class LineItemRequest {
        private String description;
        private int quantity;
        private BigDecimal unitPrice;

    }
}
