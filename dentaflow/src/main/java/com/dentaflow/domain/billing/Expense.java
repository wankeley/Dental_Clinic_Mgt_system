package com.dentaflow.domain.billing;

import com.dentaflow.domain.common.BaseEntity;
import com.dentaflow.domain.user.User;
import jakarta.persistence.*;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "expenses")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Expense extends BaseEntity {

    @NotBlank
    @Column(nullable = false, length = 200)
    private String description;

    @DecimalMin("0.01")
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @NotNull
    @Column(nullable = false)
    private LocalDate expenseDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ExpenseCategory category;

    @Column(length = 100)
    private String vendor;

    @Column(length = 50)
    private String invoiceNumber;

    @Column(length = 500)
    private String receiptUrl;

    @Column
    @Builder.Default
    private Boolean isRecurring = false;

    @Column(length = 20)
    private String recurringFrequency; // MONTHLY, QUARTERLY, YEARLY

    public enum ExpenseCategory {
        SUPPLIES, EQUIPMENT, RENT, UTILITIES, SALARY, MAINTENANCE, MARKETING, OTHER
    }
}
