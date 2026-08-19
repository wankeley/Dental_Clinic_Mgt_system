package com.dentaflow.dto;

import com.dentaflow.domain.billing.Invoice;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdateInvoiceRequest {
    private LocalDate dueDate;
    private BigDecimal discountAmount;
    private String billingNotes;
    private Invoice.Status status;
    private List<InvoiceItemDto> items;
}
