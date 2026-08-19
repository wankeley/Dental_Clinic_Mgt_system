package com.dentaflow.dto;

import com.dentaflow.domain.billing.Payment;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Data
@Builder
public class PaymentDto {
    private UUID id;
    private UUID invoiceId;
    private String invoiceNumber;
    private String patientName;
    private BigDecimal amountPaid;
    private LocalDate paymentDate;
    private Payment.PaymentMethod paymentMethod;
    private String referenceNumber;
    private Payment.Status status;
    private String notes;

    public static PaymentDto fromEntity(Payment payment) {
        String patientName = null;
        String invoiceNumber = null;

        if (payment.getInvoice() != null) {
            invoiceNumber = payment.getInvoice().getInvoiceNumber();
            if (payment.getInvoice().getPatient() != null) {
                patientName = payment.getInvoice().getPatient().getFullName();
            }
        }

        return PaymentDto.builder()
                .id(payment.getId())
                .invoiceId(payment.getInvoice() != null ? payment.getInvoice().getId() : null)
                .invoiceNumber(invoiceNumber)
                .patientName(patientName)
                .amountPaid(payment.getAmountPaid())
                .paymentDate(payment.getPaymentDate())
                .paymentMethod(payment.getPaymentMethod())
                .referenceNumber(payment.getReferenceNumber())
                .status(payment.getStatus())
                .notes(payment.getNotes())
                .build();
    }
}
