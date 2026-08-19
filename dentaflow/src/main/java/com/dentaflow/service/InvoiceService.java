package com.dentaflow.service;

import com.dentaflow.audit.AuditLogService;
import com.dentaflow.domain.billing.Invoice;
import com.dentaflow.domain.billing.InvoiceItem;

import com.dentaflow.domain.patient.Patient;
import com.dentaflow.dto.*;
import com.dentaflow.exception.BadRequestException;
import com.dentaflow.exception.ResourceNotFoundException;
import com.dentaflow.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class InvoiceService {

    private final InvoiceRepository invoiceRepository;
    private final InvoiceItemRepository invoiceItemRepository;

    private final PatientRepository patientRepository;
    private final AppointmentRepository appointmentRepository;
    private final PaymentRepository paymentRepository;
    private final AuditLogService auditLogService;
    private final ClinicalConsumptionService clinicalConsumptionService;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final org.springframework.messaging.simp.SimpMessagingTemplate messagingTemplate;

    /**
     * Create a manual invoice from the invoice-create form.
     */
    @Transactional
    public InvoiceDto createInvoice(CreateInvoiceRequest request) {
        if (request.getPatientId() == null) {
            throw new BadRequestException("Patient ID is required.");
        }
        if (request.getItems() == null || request.getItems().isEmpty()) {
            throw new BadRequestException("At least one line item is required.");
        }
        Patient patient = patientRepository.findById(request.getPatientId())
                .orElseThrow(() -> new ResourceNotFoundException("Patient", "id", request.getPatientId()));

        // Calculate subtotal from line items
        BigDecimal subTotal = request.getItems().stream()
                .map(item -> item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        com.dentaflow.domain.appointment.Appointment appointment = null;
        if (request.getAppointmentId() != null) {
            appointment = appointmentRepository.findById(request.getAppointmentId()).orElse(null);
            // Set invoiceGenerated flag on the appointment to prevent duplicate invoicing
            if (appointment != null) {
                appointment.setInvoiceGenerated(true);
                appointmentRepository.save(appointment);
            }
        } else {
            // Auto-link to the most recent appointment if not provided
            List<com.dentaflow.domain.appointment.Appointment> recentAppointments = appointmentRepository.findByPatientIdOrderByStartTimeDesc(patient.getId());
            if (recentAppointments != null && !recentAppointments.isEmpty()) {
                String currentUser = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication().getName();
                com.dentaflow.domain.appointment.Appointment bestAppt = recentAppointments.stream()
                        .filter(a -> a.getDentist() != null && a.getDentist().getUsername().equals(currentUser))
                        .findFirst()
                        .orElse(recentAppointments.get(0));
                appointment = bestAppt;
            }
        }

        BigDecimal discount = request.getDiscountAmount() != null ? request.getDiscountAmount() : BigDecimal.ZERO;
        BigDecimal grandTotal = subTotal.subtract(discount);

        LocalDate dueDate = request.getDueDate() != null ? request.getDueDate() : LocalDate.now().plusDays(14);

        String invoiceNumber = "INV-" + LocalDate.now().getYear() + "-"
                + UUID.randomUUID().toString().substring(0, 6).toUpperCase();

        Invoice invoice = Invoice.builder()
                .patient(patient)
                .appointment(appointment)
                .invoiceNumber(invoiceNumber)
                .subTotal(subTotal)
                .discountAmount(discount)
                .grandTotal(grandTotal)
                .balanceDue(grandTotal)
                .dueDate(dueDate)
                .status(request.getStatus() != null ? request.getStatus() : Invoice.Status.DRAFT)
                .billingNotes(request.getBillingNotes())
                .build();

        List<InvoiceItem> items = new ArrayList<>();
        for (CreateInvoiceRequest.LineItemRequest lineItem : request.getItems()) {
            BigDecimal lineTotal = lineItem.getUnitPrice().multiply(BigDecimal.valueOf(lineItem.getQuantity()));
            
            InvoiceItem invoiceItem = InvoiceItem.builder()
                    .invoice(invoice)
                    .description(lineItem.getQuantity() + "x " + lineItem.getDescription())
                    .quantity(lineItem.getQuantity())
                    .unitPrice(lineItem.getUnitPrice())
                    .totalPrice(lineTotal)
                    .build();
            
            items.add(invoiceItem);
        }
        
        // Explicit Inventory Deduction based on Librarian/Dentist verification
        if (request.getInventoryDeductions() != null && !request.getInventoryDeductions().isEmpty()) {
            UUID performedById = null;
            try {
                String username = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication().getName();
                performedById = userRepository.findByUsernameAndDeletedAtIsNull(username).map(com.dentaflow.domain.user.User::getId).orElse(null);
            } catch (Exception e) {
                log.warn("Could not determine user for inventory deduction: {}", e.getMessage());
            }

            clinicalConsumptionService.consumeManualList(
                    request.getInventoryDeductions(), 
                    performedById, 
                    "Deducted on Invoice Generation (#" + invoiceNumber + ")"
            );
        }
        
        invoice.setItems(items);
        Invoice saved = invoiceRepository.save(invoice);

        auditLogService.log("INVOICE_CREATED", "Invoice", saved.getId().toString(),
                "Created " + saved.getInvoiceNumber() + " for patient " + patient.getFullName()
                        + " total " + grandTotal);

        // Notify receptionists if generated by dentist (PENDING)
        if (saved.getStatus() == Invoice.Status.PENDING) {
            try {
                notificationService.sendToReceptionists(
                    "New Pending Invoice",
                    "Invoice " + saved.getInvoiceNumber() + " created for " + patient.getFullName() + ". Please confirm payment.",
                    com.dentaflow.domain.notification.Notification.Type.PAYMENT_DUE,
                    "/billing.html"
                );
            } catch (Exception e) {
                log.warn("Failed to send receptionist notification for invoice {}: {}", saved.getInvoiceNumber(), e.getMessage());
            }
        }

        // Broadcast to receptionists for real-time update
        messagingTemplate.convertAndSend("/topic/invoices", "UPDATE");

        return InvoiceDto.fromEntity(saved);
    }

    @Transactional(readOnly = true)
    public InvoiceDto getInvoice(UUID id) {
        Invoice invoice = invoiceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice", "id", id));
        return InvoiceDto.fromEntity(invoice);
    }

    @Transactional(readOnly = true)
    public List<InvoiceDto> getAllInvoices(String status, UUID patientId, String date) {
        List<Invoice> invoices = invoiceRepository.findAll();

        // Filter by status if provided
        if (status != null && !status.isEmpty()) {
            try {
                Invoice.Status statusEnum = Invoice.Status.valueOf(status.toUpperCase());
                invoices = invoices.stream()
                        .filter(inv -> inv.getStatus() == statusEnum)
                        .collect(Collectors.toList());
            } catch (IllegalArgumentException e) {
                throw new BadRequestException("Invalid invoice status: " + status);
            }
        }

        // Filter by patient if provided
        if (patientId != null) {
            invoices = invoices.stream()
                    .filter(inv -> inv.getPatient().getId().equals(patientId))
                    .collect(Collectors.toList());
        }

        // Filter by date if provided (YYYY-MM-DD format)
        if (date != null && !date.isEmpty()) {
            try {
                LocalDate filterDate = LocalDate.parse(date);
                invoices = invoices.stream()
                        .filter(inv -> inv.getCreatedAt() != null
                                && inv.getCreatedAt().toLocalDate().equals(filterDate))
                        .collect(Collectors.toList());
            } catch (Exception e) {
                throw new BadRequestException("Invalid date format. Use YYYY-MM-DD");
            }
        }

        // Sort by created date, newest first
        return invoices.stream()
                .sorted((a, b) -> b.getCreatedAt().compareTo(a.getCreatedAt()))
                .map(InvoiceDto::fromEntity)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public BillingStatsDto getBillingStats() {
        List<Invoice> allInvoices = invoiceRepository.findAll();
        LocalDate now = LocalDate.now();

        // Monthly revenue = all non-cancelled, non-draft invoices created this month
        // This represents committed/invoiced revenue (SENT + PARTIAL + PAID)
        BigDecimal monthlyRevenue = allInvoices.stream()
                .filter(inv -> inv.getCreatedAt() != null
                        && inv.getCreatedAt().toLocalDate().getMonthValue() == now.getMonthValue()
                        && inv.getCreatedAt().toLocalDate().getYear() == now.getYear()
                        && inv.getStatus() != Invoice.Status.DRAFT
                        && inv.getStatus() != Invoice.Status.CANCELLED)
                .map(Invoice::getGrandTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        // Calculate overdue balance (balance due for all non-draft, unpaid invoices)
        BigDecimal overdueBalance = allInvoices.stream()
                .filter(inv -> inv.getBalanceDue() != null
                        && inv.getBalanceDue().compareTo(BigDecimal.ZERO) > 0
                        && inv.getStatus() != Invoice.Status.CANCELLED
                        && inv.getStatus() != Invoice.Status.DRAFT)
                .map(Invoice::getBalanceDue)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        // Count draft invoices
        long draftCount = allInvoices.stream()
                .filter(inv -> inv.getStatus() == Invoice.Status.DRAFT)
                .count();

        // Count pending claims (count SENT invoices waiting for payment)
        long claimsPending = allInvoices.stream()
                .filter(inv -> inv.getStatus() == Invoice.Status.SENT)
                .count();

        // Calculate total accounts receivable (all unpaid, non-cancelled, non-draft balances)
        BigDecimal totalAR = allInvoices.stream()
                .filter(inv -> inv.getStatus() != Invoice.Status.CANCELLED
                        && inv.getStatus() != Invoice.Status.DRAFT
                        && inv.getBalanceDue() != null)
                .map(Invoice::getBalanceDue)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        // Ready to bill: completed appointments without invoices
        long readyToBillCount = appointmentRepository.findCompletedWithoutInvoice().size();

        // Paid today: sum of all payments recorded today
        List<com.dentaflow.domain.billing.Payment> allPayments = paymentRepository.findAll();
        BigDecimal paidToday = allPayments.stream()
                .filter(p -> p.getPaymentDate() != null
                        && p.getPaymentDate().equals(now))
                .map(com.dentaflow.domain.billing.Payment::getAmountPaid)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        // Total amount paid (only confirmed/paid amounts, excludes pending)
        BigDecimal totalAmountGenerated = allInvoices.stream()
                .filter(inv -> inv.getStatus() != Invoice.Status.CANCELLED
                        && inv.getStatus() != Invoice.Status.DRAFT)
                .map(inv -> inv.getPayments() != null
                        ? inv.getPayments().stream()
                                .map(com.dentaflow.domain.billing.Payment::getAmountPaid)
                                .reduce(BigDecimal.ZERO, BigDecimal::add)
                        : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return BillingStatsDto.builder()
                .monthlyRevenue(monthlyRevenue)
                .overdueBalance(overdueBalance)
                .draftCount(draftCount)
                .claimsPending(claimsPending)
                .totalAccountsReceivable(totalAR)
                .readyToBillCount(readyToBillCount)
                .paidToday(paidToday)
                .totalAmountGenerated(totalAmountGenerated)
                .build();
    }

    @Transactional
    public InvoiceDto updateInvoice(UUID id, UpdateInvoiceRequest request) {
        Invoice invoice = invoiceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice", "id", id));

        boolean isApproving = invoice.getStatus() == Invoice.Status.PENDING && request.getStatus() == Invoice.Status.SENT;

        boolean isEditable = invoice.getStatus() == Invoice.Status.DRAFT
                || invoice.getStatus() == Invoice.Status.PARTIAL
                || invoice.getStatus() == Invoice.Status.SENT
                || invoice.getStatus() == Invoice.Status.PENDING;

        if (!isApproving && !isEditable) {
            throw new BadRequestException("Only draft, pending, sent, or partially paid invoices can be modified");
        }

        if (request.getDueDate() != null) {
            invoice.setDueDate(request.getDueDate());
        }

        // Update line items if provided
        if (request.getItems() != null && !request.getItems().isEmpty()) {
            // Remove existing line items
            invoiceItemRepository.deleteByInvoiceId(id);
            
            // Add new line items
            BigDecimal newSubTotal = BigDecimal.ZERO;
            for (InvoiceItemDto itemDto : request.getItems()) {
                InvoiceItem item = InvoiceItem.builder()
                        .invoice(invoice)
                        .description(itemDto.getDescription())
                        .quantity(itemDto.getQuantity())
                        .unitPrice(itemDto.getUnitPrice())
                        .totalPrice(itemDto.getUnitPrice().multiply(BigDecimal.valueOf(itemDto.getQuantity())))
                        .build();
                invoiceItemRepository.save(item);
                newSubTotal = newSubTotal.add(item.getTotalPrice());
            }
            
            invoice.setSubTotal(newSubTotal);
            
            // Recalculate grand total and balance due with new subtotal
            BigDecimal discount = request.getDiscountAmount() != null ? request.getDiscountAmount() : invoice.getDiscountAmount();
            BigDecimal newGrandTotal = newSubTotal.subtract(discount);
            if (newGrandTotal.compareTo(BigDecimal.ZERO) < 0) {
                newGrandTotal = BigDecimal.ZERO;
            }
            invoice.setGrandTotal(newGrandTotal);
            
            BigDecimal totalPaid = BigDecimal.ZERO;
            if (invoice.getPayments() != null) {
                totalPaid = invoice.getPayments().stream()
                        .filter(p -> p.getStatus() == com.dentaflow.domain.billing.Payment.Status.COMPLETED)
                        .map(com.dentaflow.domain.billing.Payment::getAmountPaid)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
            }
            BigDecimal newBalanceDue = newGrandTotal.subtract(totalPaid);
            if (newBalanceDue.compareTo(BigDecimal.ZERO) <= 0) {
                invoice.setBalanceDue(BigDecimal.ZERO);
                invoice.setStatus(Invoice.Status.PAID);
            } else {
                invoice.setBalanceDue(newBalanceDue);
                if (totalPaid.compareTo(BigDecimal.ZERO) > 0) {
                    invoice.setStatus(Invoice.Status.PARTIAL);
                } else if (invoice.getStatus() == Invoice.Status.DRAFT) {
                    // keep DRAFT status
                } else {
                    invoice.setStatus(Invoice.Status.SENT);
                }
            }
        } else if (request.getDiscountAmount() != null) {
            // If only discount is changed (no line items), recalculate
            invoice.setDiscountAmount(request.getDiscountAmount());

            BigDecimal newGrandTotal = invoice.getSubTotal()
                    .subtract(request.getDiscountAmount());
            if (newGrandTotal.compareTo(BigDecimal.ZERO) < 0) {
                newGrandTotal = BigDecimal.ZERO;
            }
            invoice.setGrandTotal(newGrandTotal);

            BigDecimal totalPaid = BigDecimal.ZERO;
            if (invoice.getPayments() != null) {
                totalPaid = invoice.getPayments().stream()
                        .filter(p -> p.getStatus() == com.dentaflow.domain.billing.Payment.Status.COMPLETED)
                        .map(com.dentaflow.domain.billing.Payment::getAmountPaid)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
            }
            BigDecimal newBalanceDue = newGrandTotal.subtract(totalPaid);
            if (newBalanceDue.compareTo(BigDecimal.ZERO) <= 0) {
                invoice.setBalanceDue(BigDecimal.ZERO);
                invoice.setStatus(Invoice.Status.PAID);
            } else {
                invoice.setBalanceDue(newBalanceDue);
                if (totalPaid.compareTo(BigDecimal.ZERO) > 0) {
                    invoice.setStatus(Invoice.Status.PARTIAL);
                } else if (invoice.getStatus() == Invoice.Status.DRAFT) {
                    // keep DRAFT status
                } else {
                    invoice.setStatus(Invoice.Status.SENT);
                }
            }
        }

        if (request.getBillingNotes() != null) {
            invoice.setBillingNotes(request.getBillingNotes());
        }

        if (request.getStatus() != null && request.getStatus() != invoice.getStatus()) {
            invoice.setStatus(request.getStatus());
        }

        invoice = invoiceRepository.save(invoice);
        auditLogService.log("INVOICE_UPDATED", "Invoice", id.toString(),
                "Updated invoice " + invoice.getInvoiceNumber());
        
        // Broadcast updates
        messagingTemplate.convertAndSend("/topic/invoices", "UPDATE");

        return InvoiceDto.fromEntity(invoice);
    }

    @Transactional
    public void deleteInvoice(UUID id) {
        Invoice invoice = invoiceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice", "id", id));
        invoice.softDelete();
        invoiceRepository.save(invoice);
        auditLogService.log("INVOICE_DELETED", "Invoice", id.toString(),
                "Soft deleted invoice " + invoice.getInvoiceNumber());
        messagingTemplate.convertAndSend("/topic/invoices", "UPDATE");
    }

    @Transactional(readOnly = true)
    public List<InvoiceDto> getInvoicesByPatient(UUID patientId) {
        return invoiceRepository.findByPatientIdOrderByCreatedAtDesc(patientId).stream()
                .map(InvoiceDto::fromEntity)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<InvoiceDto> getUnpaidInvoices(LocalDate beforeDate) {
        List<Invoice> unpaid = invoiceRepository.findAll().stream()
                .filter(inv -> inv.getBalanceDue() != null 
                        && inv.getBalanceDue().compareTo(BigDecimal.ZERO) > 0
                        && inv.getStatus() != Invoice.Status.CANCELLED
                        && inv.getStatus() != Invoice.Status.DRAFT
                        && inv.getDeletedAt() == null)
                .collect(Collectors.toList());
        
        if (beforeDate != null) {
            unpaid = unpaid.stream()
                    .filter(inv -> inv.getDueDate() != null && inv.getDueDate().isBefore(beforeDate))
                    .collect(Collectors.toList());
        }
        
        return unpaid.stream()
                .map(InvoiceDto::fromEntity)
                .collect(Collectors.toList());
    }
}
