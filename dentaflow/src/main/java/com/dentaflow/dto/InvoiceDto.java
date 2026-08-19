package com.dentaflow.dto;

import com.dentaflow.domain.billing.Invoice;
import com.dentaflow.domain.billing.Payment;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Data
@Builder
public class InvoiceDto {
    private UUID id;
    private UUID patientId;
    private String patientName;
    private UUID appointmentId;
    private String dentistName;

    private String invoiceNumber;
    private BigDecimal subTotal;
    private BigDecimal discountAmount;
    private BigDecimal grandTotal;
    private BigDecimal balanceDue;
    private BigDecimal totalAmountPaid;
    private LocalDate issueDate;
    private LocalDate dueDate;
    private Invoice.Status status;
    private String billingNotes;
    private LocalDateTime createdAt;

    // Auto-calculated fields
    private boolean isOverdue;
    private BigDecimal paymentProgress; // 0-100 percentage paid

    private List<InvoiceItemDto> items;
    private List<PaymentDto> payments;

    public static InvoiceDto fromEntity(Invoice invoice) {
        LocalDate createdDate = invoice.getCreatedAt() != null ? invoice.getCreatedAt().toLocalDate() : LocalDate.now();
        LocalDate dueDate = invoice.getDueDate() != null ? invoice.getDueDate() : createdDate.plusDays(14);

        String dentistNameStr = null;
        if (invoice.getAppointment() != null && invoice.getAppointment().getDentist() != null) {
            dentistNameStr = "Dr. " + invoice.getAppointment().getDentist().getFirstName() + " " + invoice.getAppointment().getDentist().getLastName();
        }

        // Calculate total amount paid from completed payments
        BigDecimal totalPaid = BigDecimal.ZERO;
        if (invoice.getPayments() != null) {
            totalPaid = invoice.getPayments().stream()
                    .filter(p -> p.getStatus() == Payment.Status.COMPLETED)
                    .map(Payment::getAmountPaid)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
        }

        // Calculate payment progress percentage (0-100)
        BigDecimal progress = BigDecimal.ZERO;
        if (invoice.getGrandTotal() != null && invoice.getGrandTotal().compareTo(BigDecimal.ZERO) > 0) {
            progress = totalPaid.multiply(new BigDecimal("100"))
                    .divide(invoice.getGrandTotal(), 0, RoundingMode.HALF_UP);
        }

        return InvoiceDto.builder()
                .id(invoice.getId())
                .patientId(invoice.getPatient().getId())
                .patientName(invoice.getPatient().getFullName())
                .appointmentId(invoice.getAppointment() != null ? invoice.getAppointment().getId() : null)
                .dentistName(dentistNameStr)

                .invoiceNumber(invoice.getInvoiceNumber())
                .subTotal(invoice.getSubTotal())
                .discountAmount(invoice.getDiscountAmount())
                .grandTotal(invoice.getGrandTotal())
                .balanceDue(invoice.getBalanceDue())
                .totalAmountPaid(totalPaid)
                .issueDate(createdDate)
                .dueDate(dueDate)
                .status(invoice.getStatus())
                .billingNotes(invoice.getBillingNotes())
                .createdAt(invoice.getCreatedAt())
                .isOverdue(dueDate.isBefore(LocalDate.now()) && invoice.getStatus() != Invoice.Status.PAID)
                .paymentProgress(progress)
                .items(invoice.getItems() != null ? invoice.getItems().stream().map(InvoiceItemDto::fromEntity).collect(Collectors.toList()) : List.of())
                .payments(invoice.getPayments() != null ? invoice.getPayments().stream().map(PaymentDto::fromEntity).collect(Collectors.toList()) : List.of())
                .build();
    }
}
