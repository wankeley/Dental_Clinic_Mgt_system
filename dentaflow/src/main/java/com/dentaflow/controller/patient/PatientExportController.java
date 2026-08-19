package com.dentaflow.controller.patient;

import com.dentaflow.service.PatientExportService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.UUID;

/**
 * Controller for exporting patient records for HEFRA compliance.
 */
@RestController
@RequestMapping("/api/patients/export")
@RequiredArgsConstructor
public class PatientExportController {

    private final PatientExportService patientExportService;

    /**
     * Export complete patient record as PDF.
     * Includes demographics, medical history, clinical notes with edit history,
     * visit summaries, invoices, payments, and document list.
     */
    @GetMapping(value = "/{patientId}/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasAuthority('PATIENT_VIEW') or hasRole('SUPER_ADMIN')")
    public ResponseEntity<byte[]> exportPatientRecordPdf(@PathVariable UUID patientId) {
        try {
            byte[] pdfBytes = patientExportService.generatePatientRecordPdf(patientId);
            
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_PDF);
            headers.setContentDispositionFormData("attachment", "patient-record-" + patientId + ".pdf");
            
            return new ResponseEntity<>(pdfBytes, headers, HttpStatus.OK);
        } catch (IOException e) {
            throw new RuntimeException("Failed to generate patient record PDF", e);
        }
    }
}
