package com.dentaflow.service;

import com.dentaflow.audit.AuditLogService;
import com.dentaflow.domain.billing.Invoice;
import com.dentaflow.domain.billing.Payment;
import com.dentaflow.domain.patient.Patient;
import com.dentaflow.dto.InvoiceDto;
import com.dentaflow.dto.PaymentDto;
import com.dentaflow.dto.RecordPaymentRequest;
import com.dentaflow.exception.BadRequestException;
import com.dentaflow.exception.ResourceNotFoundException;
import com.dentaflow.repository.InvoiceRepository;
import com.dentaflow.repository.PaymentRepository;
import com.dentaflow.repository.PatientRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final InvoiceRepository invoiceRepository;
    private final AuditLogService auditLogService;
    private final NotificationService notificationService;
    private final com.dentaflow.repository.UserRepository userRepository;
    private final PatientRepository patientRepository;

    @Transactional
    public InvoiceDto registerPayment(UUID invoiceId, BigDecimal amount, Payment.PaymentMethod method, String reference) {
        Invoice invoice = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice", "id", invoiceId));

        if (invoice.getStatus() == Invoice.Status.PAID) {
            throw new BadRequestException("Invoice is already fully paid.");
        }
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("Payment amount must be greater than zero.");
        }
        if (amount.compareTo(invoice.getBalanceDue()) > 0) {
            throw new BadRequestException("Payment amount exceeds balance due (" + invoice.getBalanceDue() + ").");
        }

        Payment payment = Payment.builder()
                .invoice(invoice)
                .amountPaid(amount)
                .paymentDate(LocalDate.now())
                .paymentMethod(method)
                .referenceNumber(reference)
                .status(Payment.Status.COMPLETED)
                .build();

        payment = paymentRepository.save(payment);
        invoice.getPayments().add(payment);

        // Update Invoice balances and status recursively
        invoice.setBalanceDue(invoice.getBalanceDue().subtract(amount));
        
        if (invoice.getBalanceDue().compareTo(BigDecimal.ZERO) == 0) {
            invoice.setStatus(Invoice.Status.PAID);
        } else {
            invoice.setStatus(Invoice.Status.PARTIAL);
        }

        invoice = invoiceRepository.save(invoice);

        if (invoice.getStatus() == Invoice.Status.PAID) {
            notifyDentistOfPayment(invoice);
        }

        auditLogService.log("PAYMENT_REGISTERED", "Payment", payment.getId().toString(), 
                "Received " + amount + " via " + method + " for " + invoice.getInvoiceNumber());

        return InvoiceDto.fromEntity(invoice);
    }

    @Transactional
    public PaymentDto recordPayment(UUID invoiceId, RecordPaymentRequest request) {
        registerPayment(invoiceId, request.getAmount(), request.getMethod(), request.getReferenceNumber());
        
        Invoice invoice = invoiceRepository.findById(invoiceId).orElseThrow();
        List<Payment> payments = paymentRepository.findByInvoiceIdOrderByPaymentDateDesc(invoiceId);
        
        return payments.isEmpty() ? null : PaymentDto.fromEntity(payments.get(0));
    }

    @Transactional(readOnly = true)
    public List<PaymentDto> getPaymentsByInvoice(UUID invoiceId) {
        invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice", "id", invoiceId));

        return paymentRepository.findByInvoiceIdOrderByPaymentDateDesc(invoiceId).stream()
                .map(PaymentDto::fromEntity)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<PaymentDto> getRecentPayments(int limit) {
        return paymentRepository.findAll(PageRequest.of(0, Math.min(limit, 100))).stream()
                .sorted((a, b) -> b.getPaymentDate().compareTo(a.getPaymentDate()))
                .map(PaymentDto::fromEntity)
                .collect(Collectors.toList());
    }

    @Transactional
    public PaymentDto confirmPayment(UUID paymentId) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment", "id", paymentId));

        if (payment.getStatus() == Payment.Status.COMPLETED) {
            throw new BadRequestException("Payment is already confirmed");
        }

        payment.setStatus(Payment.Status.COMPLETED);
        Payment savedPayment = paymentRepository.save(payment);

        auditLogService.log("PAYMENT_CONFIRMED", "Payment", paymentId.toString(), "Payment confirmed");

        return PaymentDto.fromEntity(savedPayment);
    }

    private void notifyDentistOfPayment(Invoice invoice) {
        try {
            // Find the dentist who performed the treatment
            // Usually linked through Appointment -> Dentist
            if (invoice.getAppointment() != null && invoice.getAppointment().getDentist() != null) {
                com.dentaflow.domain.user.User dentist = invoice.getAppointment().getDentist();
                notificationService.sendToUser(
                    dentist.getId(),
                    "Payment Received",
                    "Invoice " + invoice.getInvoiceNumber() + " for patient " +
                    invoice.getPatient().getFullName() + " has been fully paid.",
                    com.dentaflow.domain.notification.Notification.Type.PAYMENT_DUE,
                    "/billing.html" // Link to billing for confirmation
                );
            }
        } catch (Exception e) {
            log.error("Failed to notify dentist of payment", e);
        }
    }

    @Transactional
    public PaymentDto processRefund(UUID paymentId, BigDecimal refundAmount, String reason) {
        Payment originalPayment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment", "id", paymentId));

        if (originalPayment.getStatus() != Payment.Status.COMPLETED) {
            throw new BadRequestException("Can only refund completed payments.");
        }

        if (refundAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("Refund amount must be greater than zero.");
        }

        if (refundAmount.compareTo(originalPayment.getAmountPaid()) > 0) {
            throw new BadRequestException("Refund amount cannot exceed original payment amount.");
        }

        Invoice invoice = originalPayment.getInvoice();
        Patient patient = invoice.getPatient();

        // Create negative payment record for the refund
        Payment refundPayment = Payment.builder()
                .invoice(invoice)
                .amountPaid(refundAmount.negate())
                .paymentDate(LocalDate.now())
                .paymentMethod(originalPayment.getPaymentMethod())
                .referenceNumber("REFUND-" + originalPayment.getReferenceNumber())
                .status(Payment.Status.COMPLETED)
                .build();

        refundPayment = paymentRepository.save(refundPayment);
        invoice.getPayments().add(refundPayment);

        // Add credit to patient balance
        BigDecimal currentBalance = patient.getCreditBalance() != null ? patient.getCreditBalance() : BigDecimal.ZERO;
        patient.setCreditBalance(currentBalance.add(refundAmount));
        patientRepository.save(patient);

        // Update invoice balance (increase since we're refunding)
        invoice.setBalanceDue(invoice.getBalanceDue().add(refundAmount));

        // Update invoice status based on new balance
        if (invoice.getBalanceDue().compareTo(BigDecimal.ZERO) > 0) {
            invoice.setStatus(Invoice.Status.PARTIAL);
        } else if (invoice.getBalanceDue().compareTo(BigDecimal.ZERO) == 0) {
            invoice.setStatus(Invoice.Status.PAID);
        }

        invoice = invoiceRepository.save(invoice);

        auditLogService.log("PAYMENT_REFUNDED", "Payment", refundPayment.getId().toString(),
                "Refunded " + refundAmount + " from payment " + originalPayment.getId() + ". Reason: " + (reason != null ? reason : "Not specified"));

        return PaymentDto.fromEntity(refundPayment);
    }
}
