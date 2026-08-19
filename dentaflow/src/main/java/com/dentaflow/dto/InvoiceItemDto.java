package com.dentaflow.dto;

import com.dentaflow.domain.billing.InvoiceItem;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.util.UUID;

@Data
@Builder
public class InvoiceItemDto {
    private UUID id;

    private String description;
    private int quantity;
    private BigDecimal unitPrice;
    private BigDecimal totalPrice;

    public static InvoiceItemDto fromEntity(InvoiceItem item) {
        return InvoiceItemDto.builder()
                .id(item.getId())

                .description(item.getDescription())
                .quantity(item.getQuantity())
                .unitPrice(item.getUnitPrice())
                .totalPrice(item.getTotalPrice())
                .build();
    }
}
