package com.dentaflow.controller.billing;

import com.dentaflow.domain.billing.Payment;
import com.dentaflow.dto.ApiResponse;
import com.dentaflow.dto.InvoiceDto;
import com.dentaflow.dto.PaymentDto;
import com.dentaflow.dto.RecordPaymentRequest;
import com.dentaflow.service.PaymentService;
import com.dentaflow.service.PaymentReceiptPdfService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/billing/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;
    private final PaymentReceiptPdfService paymentReceiptPdfService;

    @PostMapping("/register")
    @PreAuthorize("hasAuthority('BILLING_EDIT') or hasRole('RECEPTIONIST') or hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN')")
    public ApiResponse<InvoiceDto> registerPayment(
            @RequestParam UUID invoiceId,
            @RequestParam BigDecimal amount,
            @RequestParam Payment.PaymentMethod method,
            @RequestParam(required = false) String referenceNumber) {
        
        InvoiceDto updatedInvoice = paymentService.registerPayment(invoiceId, amount, method, referenceNumber);
        
        String msg = updatedInvoice.getBalanceDue().compareTo(BigDecimal.ZERO) == 0 ? 
                "Payment accepted. Invoice fully paid." : 
                "Partial payment accepted. Balance remaining: " + updatedInvoice.getBalanceDue();
                
        return ApiResponse.success(msg, updatedInvoice);
    }

    @PostMapping("/{invoiceId}/record")
    @PreAuthorize("hasAuthority('BILLING_EDIT') or hasRole('RECEPTIONIST') or hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN')")
    public ApiResponse<PaymentDto> recordPayment(
            @PathVariable UUID invoiceId,
            @RequestBody RecordPaymentRequest request) {
        
        PaymentDto payment = paymentService.recordPayment(invoiceId, request);
        return ApiResponse.created("Payment recorded successfully", payment);
    }

    @GetMapping("/{invoiceId}")
    @PreAuthorize("hasAuthority('BILLING_VIEW') or hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN') or hasRole('RECEPTIONIST') or hasRole('DENTIST')")
    public ApiResponse<List<PaymentDto>> getPaymentsByInvoice(@PathVariable UUID invoiceId) {
        return ApiResponse.success(paymentService.getPaymentsByInvoice(invoiceId));
    }

    @GetMapping("/recent")
    @PreAuthorize("hasAuthority('BILLING_VIEW') or hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN') or hasRole('RECEPTIONIST')")
    public ApiResponse<List<PaymentDto>> getRecentPayments(
            @RequestParam(defaultValue = "10") int limit) {
        return ApiResponse.success(paymentService.getRecentPayments(limit));
    }

    @PutMapping("/{paymentId}/confirm")
    @PreAuthorize("hasAuthority('BILLING_EDIT') or hasRole('RECEPTIONIST') or hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN')")
    public ApiResponse<PaymentDto> confirmPayment(@PathVariable UUID paymentId) {
        return ApiResponse.success("Payment confirmed", paymentService.confirmPayment(paymentId));
    }

    @PostMapping("/{paymentId}/refund")
    @PreAuthorize("hasAuthority('BILLING_EDIT') or hasRole('RECEPTIONIST') or hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN')")
    public ApiResponse<PaymentDto> processRefund(
            @PathVariable UUID paymentId,
            @RequestParam BigDecimal refundAmount,
            @RequestParam(required = false) String reason) {
        return ApiResponse.success("Refund processed successfully", paymentService.processRefund(paymentId, refundAmount, reason));
    }

    @GetMapping(value = "/{paymentId}/receipt", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasAuthority('BILLING_VIEW') or hasRole('RECEPTIONIST') or hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN')")
    public ResponseEntity<byte[]> downloadPaymentReceipt(@PathVariable UUID paymentId) {
        byte[] pdfBytes = paymentReceiptPdfService.generateReceipt(paymentId);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header("Content-Disposition", "attachment; filename=payment-receipt-" + paymentId.toString().substring(0, 8) + ".pdf")
                .body(pdfBytes);
    }
}
