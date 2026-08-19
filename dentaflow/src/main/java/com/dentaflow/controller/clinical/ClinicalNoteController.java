package com.dentaflow.controller.clinical;

import com.dentaflow.dto.ApiResponse;
import com.dentaflow.dto.AppointmentResponseDto;
import com.dentaflow.dto.ClinicalNoteDto;
import com.dentaflow.dto.ClinicalNoteRequestDto;
import com.dentaflow.dto.PagedResponse;
import com.dentaflow.service.ClinicalNoteService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/clinical/notes")
@RequiredArgsConstructor
public class ClinicalNoteController {

    private final ClinicalNoteService clinicalNoteService;
    private final com.dentaflow.service.ClinicalFileService clinicalFileService;
    private final com.dentaflow.repository.ClinicalNoteRepository clinicalNoteRepository;

    @GetMapping
    @PreAuthorize("hasAuthority('CLINICAL_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<PagedResponse<ClinicalNoteDto>> getNotes(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return ApiResponse.success(clinicalNoteService.getPagedNotes(keyword, dateFrom, dateTo, pageable));
    }

    @GetMapping("/patient/{patientId}")
    @PreAuthorize("hasAuthority('CLINICAL_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<List<ClinicalNoteDto>> getNotesByPatient(@PathVariable String patientId) {
        return ApiResponse.success(clinicalNoteService.getNotesByPatientId(patientId));
    }

    @GetMapping("/stats")
    @PreAuthorize("hasAuthority('CLINICAL_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<Map<String, Object>> getStats() {
        return ApiResponse.success(clinicalNoteService.getStats());
    }

    @GetMapping("/appointments/without-note")
    @PreAuthorize("hasAuthority('CLINICAL_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<List<AppointmentResponseDto>> getAppointmentsWithoutNote() {
        return ApiResponse.success(clinicalNoteService.getAppointmentsWithoutNote());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('CLINICAL_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<ClinicalNoteDto> createNote(@Valid @RequestBody ClinicalNoteRequestDto request) {
        return ApiResponse.created("Note created successfully", clinicalNoteService.createNote(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('CLINICAL_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<ClinicalNoteDto> updateNote(
            @PathVariable UUID id,
            @Valid @RequestBody ClinicalNoteRequestDto request) {
        return ApiResponse.success("Note updated successfully", clinicalNoteService.updateNote(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('CLINICAL_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<String> deleteNote(@PathVariable UUID id) {
        clinicalNoteService.deleteNote(id);
        return ApiResponse.success("Note deleted successfully");
    }

    @PostMapping("/{id}/attachments")
    @PreAuthorize("hasAuthority('CLINICAL_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<String> uploadNoteAttachments(
            @PathVariable UUID id,
            @RequestParam("files") MultipartFile[] files) {
        
        com.dentaflow.domain.clinical.ClinicalNote note = clinicalNoteRepository.findById(id)
            .orElseThrow(() -> new com.dentaflow.exception.ResourceNotFoundException("ClinicalNote", "id", id));
            
        for (MultipartFile file : files) {
            clinicalFileService.uploadClinicalFile(
                file, 
                note.getAppointment().getPatient().getId(), 
                note.getAppointment().getId(), 
                com.dentaflow.domain.clinical.ClinicalFile.FileCategory.DOCUMENT, 
                note
            );
        }
        return ApiResponse.success("Files successfully attached to note");
    }

    @GetMapping(value = "/{id}/pdf", produces = org.springframework.http.MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasAuthority('CLINICAL_VIEW') or hasRole('SUPER_ADMIN')")
    public org.springframework.http.ResponseEntity<byte[]> downloadClinicalNotePdf(@PathVariable UUID id) {
        com.dentaflow.domain.clinical.ClinicalNote note = clinicalNoteRepository.findById(id)
            .orElseThrow(() -> new com.dentaflow.exception.ResourceNotFoundException("ClinicalNote", "id", id));

        byte[] pdfBytes = clinicalNoteService.generateClinicalNotePdf(note);
        return org.springframework.http.ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=\"clinical-note-" + id + ".pdf\"")
                .body(pdfBytes);
    }

    @GetMapping("/{id}/edit-history")
    @PreAuthorize("hasAuthority('CLINICAL_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<List<com.dentaflow.dto.ClinicalNoteEditHistoryDto>> getEditHistory(@PathVariable UUID id) {
        return ApiResponse.success(clinicalNoteService.getEditHistory(id));
    }
}
