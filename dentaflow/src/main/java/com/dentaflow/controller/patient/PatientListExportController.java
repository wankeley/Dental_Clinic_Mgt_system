package com.dentaflow.controller.patient;

import com.dentaflow.dto.PatientRequestDto;
import com.dentaflow.service.PatientListExportService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Controller for exporting patient lists to Excel and PDF for HEFRA compliance.
 */
@RestController
@RequestMapping("/api/patients/list/export")
@RequiredArgsConstructor
public class PatientListExportController {

    private final PatientListExportService patientListExportService;

    /**
     * Export filtered patient list to Excel (.xlsx)
     * Accepts a list of patient IDs to export.
     */
    @PostMapping(value = "/excel", produces = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    @PreAuthorize("hasAuthority('PATIENT_VIEW') or hasRole('SUPER_ADMIN')")
    public ResponseEntity<byte[]> exportToExcel(@Valid @RequestBody List<UUID> patientIds) {
        try {
            byte[] excelBytes = patientListExportService.exportToExcel(patientIds);
            
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
            headers.setContentDispositionFormData("attachment", "patient-list.xlsx");
            
            return new ResponseEntity<>(excelBytes, headers, HttpStatus.OK);
        } catch (IOException e) {
            throw new RuntimeException("Failed to generate patient list Excel", e);
        }
    }

    /**
     * Export filtered patient list to PDF
     * Accepts a list of patient IDs to export.
     */
    @PostMapping(value = "/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasAuthority('PATIENT_VIEW') or hasRole('SUPER_ADMIN')")
    public ResponseEntity<byte[]> exportToPdf(@Valid @RequestBody List<UUID> patientIds) {
        try {
            byte[] pdfBytes = patientListExportService.exportToPdf(patientIds);
            
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_PDF);
            headers.setContentDispositionFormData("attachment", "patient-list.pdf");
            
            return new ResponseEntity<>(pdfBytes, headers, HttpStatus.OK);
        } catch (IOException e) {
            throw new RuntimeException("Failed to generate patient list PDF", e);
        }
    }
}
