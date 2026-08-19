package com.dentaflow.dto;

import com.dentaflow.domain.billing.Expense;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Data
@Builder
public class ExpenseDto {

    private UUID id;
    private String description;
    private BigDecimal amount;
    private LocalDate expenseDate;
    private String category;
    private String vendor;
    private String invoiceNumber;
    private String receiptUrl;
    private Boolean isRecurring;
    private String recurringFrequency;
    private String createdByName;
    private LocalDateTime createdAt;

    public static ExpenseDto fromEntity(Expense expense) {
        return ExpenseDto.builder()
                .id(expense.getId())
                .description(expense.getDescription())
                .amount(expense.getAmount())
                .expenseDate(expense.getExpenseDate())
                .category(expense.getCategory() != null ? expense.getCategory().name() : null)
                .vendor(expense.getVendor())
                .invoiceNumber(expense.getInvoiceNumber())
                .receiptUrl(expense.getReceiptUrl())
                .isRecurring(expense.getIsRecurring())
                .recurringFrequency(expense.getRecurringFrequency())
                .createdByName(expense.getCreatedBy())
                .createdAt(expense.getCreatedAt())
                .build();
    }
}
