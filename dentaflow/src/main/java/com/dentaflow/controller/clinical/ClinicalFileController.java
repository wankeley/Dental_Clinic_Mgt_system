package com.dentaflow.controller.clinical;

import com.dentaflow.domain.clinical.ClinicalFile;
import com.dentaflow.dto.ApiResponse;
import com.dentaflow.dto.ClinicalFileDto;
import com.dentaflow.service.ClinicalFileService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/clinical/files")
@RequiredArgsConstructor
public class ClinicalFileController {

    private final ClinicalFileService clinicalFileService;

    @PostMapping("/upload")
    @PreAuthorize("hasAuthority('CLINICAL_EDIT')")
    public ApiResponse<ClinicalFileDto> uploadFile(
            @RequestParam("file") MultipartFile file,
            @RequestParam UUID patientId,
            @RequestParam(required = false) UUID appointmentId,
            @RequestParam ClinicalFile.FileCategory category) {
        
        ClinicalFileDto saved = clinicalFileService.uploadClinicalFile(file, patientId, appointmentId, category);
        return ApiResponse.created("Clinical file uploaded", saved);
    }

    @GetMapping("/patient/{patientId}")
    @PreAuthorize("hasAuthority('CLINICAL_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<List<ClinicalFileDto>> getFilesByPatient(@PathVariable String patientId) {
        return ApiResponse.success(clinicalFileService.getFilesByPatientId(patientId));
    }

    @GetMapping("/{fileId}/download")
    @PreAuthorize("hasAuthority('CLINICAL_VIEW')")
    public ResponseEntity<Resource> downloadFile(@PathVariable UUID fileId) {
        Resource resource = clinicalFileService.downloadClinicalFile(fileId);
        
        // Return file stream directly, not wrapped in JSON ApiResponse
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + resource.getFilename() + "\"");
        
        return ResponseEntity.status(HttpStatus.OK)
                .headers(headers)
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(resource);
    }
}
