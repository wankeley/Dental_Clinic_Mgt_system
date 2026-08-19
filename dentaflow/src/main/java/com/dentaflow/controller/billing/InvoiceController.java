package com.dentaflow.controller.billing;

import com.dentaflow.dto.ApiResponse;
import com.dentaflow.dto.BillingStatsDto;
import com.dentaflow.dto.CreateInvoiceRequest;
import com.dentaflow.dto.InvoiceDto;
import com.dentaflow.dto.UpdateInvoiceRequest;
import com.dentaflow.service.InvoiceService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/billing/invoices")
@RequiredArgsConstructor
public class InvoiceController {

    private final InvoiceService invoiceService;

    @PostMapping
    @PreAuthorize("hasAuthority('BILLING_EDIT') or hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN') or hasRole('RECEPTIONIST') or hasRole('DENTIST')")
    public ApiResponse<InvoiceDto> createInvoice(@RequestBody CreateInvoiceRequest request) {
        return ApiResponse.created("Invoice created successfully", invoiceService.createInvoice(request));
    }



    @GetMapping
    @PreAuthorize("hasAuthority('BILLING_VIEW') or hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN') or hasRole('RECEPTIONIST') or hasRole('DENTIST')")
    public ApiResponse<List<InvoiceDto>> getAllInvoices(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID patientId,
            @RequestParam(required = false) String date) {
        return ApiResponse.success(invoiceService.getAllInvoices(status, patientId, date));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('BILLING_VIEW') or hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN') or hasRole('RECEPTIONIST') or hasRole('DENTIST')")
    public ApiResponse<InvoiceDto> getInvoice(@PathVariable UUID id) {
        return ApiResponse.success(invoiceService.getInvoice(id));
    }

    @GetMapping("/stats")
    @PreAuthorize("hasAuthority('BILLING_VIEW') or hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN') or hasRole('RECEPTIONIST')")
    public ApiResponse<BillingStatsDto> getDashboardStats() {
        return ApiResponse.success(invoiceService.getBillingStats());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('BILLING_EDIT') or hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN') or hasRole('RECEPTIONIST') or hasRole('DENTIST')")
    public ApiResponse<InvoiceDto> updateInvoice(
            @PathVariable UUID id,
            @RequestBody UpdateInvoiceRequest request) {
        return ApiResponse.success("Invoice updated successfully", invoiceService.updateInvoice(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('BILLING_EDIT') or hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN') or hasRole('RECEPTIONIST')")
    public ApiResponse<String> deleteInvoice(@PathVariable UUID id) {
        invoiceService.deleteInvoice(id);
        return ApiResponse.success("Invoice deleted successfully");
    }

    @GetMapping("/patient/{patientId}")
    @PreAuthorize("hasAuthority('BILLING_VIEW') or hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN') or hasRole('RECEPTIONIST') or hasRole('DENTIST')")
    public ApiResponse<List<InvoiceDto>> getPatientInvoices(@PathVariable UUID patientId) {
        return ApiResponse.success(invoiceService.getInvoicesByPatient(patientId));
    }

    @GetMapping("/unpaid")
    @PreAuthorize("hasAuthority('BILLING_VIEW') or hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN') or hasRole('RECEPTIONIST')")
    public ApiResponse<List<InvoiceDto>> getUnpaidInvoices(
            @RequestParam(required = false) LocalDate beforeDate) {
        return ApiResponse.success(invoiceService.getUnpaidInvoices(beforeDate));
    }

    // PDF Generation endpoint will integrate directly with the frontend to trigger a download window
    @GetMapping("/{id}/pdf")
    @PreAuthorize("hasAuthority('BILLING_VIEW') or hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN') or hasRole('RECEPTIONIST') or hasRole('DENTIST')")
    public ApiResponse<String> downloadInvoicePdf(@PathVariable UUID id) {
        // Placeholder for PDF generation mapping (Phase 1 ReportService integration)
        return ApiResponse.success("PDF generation triggered. URL valid for 5 minutes.", "/downloads/temp/" + id + ".pdf");
    }
}
