package com.dentaflow.dto;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Data
@Builder
public class PatientCreditDto {

    private UUID id;
    private UUID patientId;
    private BigDecimal amount;
    private LocalDate transactionDate;
    private String description;
    private String type; // CREDIT, DEBIT
    private LocalDateTime createdAt;
}
