package com.dentaflow.controller.clinical;

import com.dentaflow.audit.AuditLogService;
import com.dentaflow.domain.clinical.ClinicalFile;
import com.dentaflow.dto.ApiResponse;
import com.dentaflow.dto.ClinicalFileDto;
import com.dentaflow.dto.DocumentVersionDto;
import com.dentaflow.exception.BadRequestException;
import com.dentaflow.exception.ResourceNotFoundException;
import com.dentaflow.file.FileStorageService;
import com.dentaflow.repository.ClinicalFileRepository;
import com.dentaflow.repository.PatientRepository;
import com.dentaflow.security.CustomUserDetails;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/documents")
@RequiredArgsConstructor
@Slf4j
public class DocumentController {

    private final ClinicalFileRepository fileRepository;
    private final PatientRepository patientRepository;
    private final FileStorageService fileStorageService;
    private final AuditLogService auditLogService;

    @PostMapping("/upload")
    @PreAuthorize("hasAuthority('DOCUMENT_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<ClinicalFileDto> uploadDocument(
            @RequestParam("file") MultipartFile file,
            @RequestParam UUID patientId,
            @RequestParam(required = false) ClinicalFile.FileCategory category,
            @RequestParam(required = false) ClinicalFile.DocumentCategory documentCategory,
            @RequestParam(required = false) String description) {

        patientRepository.findById(patientId)
                .orElseThrow(() -> new ResourceNotFoundException("Patient", "id", patientId));

        String storedPath = fileStorageService.store(file, "documents");

        ClinicalFile doc = ClinicalFile.builder()
                .patient(patientRepository.findById(patientId).orElseThrow())
                .originalFilename(file.getOriginalFilename())
                .storedPath(storedPath)
                .fileType(file.getContentType())
                .sizeBytes(file.getSize())
                .category(category != null ? category : ClinicalFile.FileCategory.DOCUMENT)
                .documentCategory(documentCategory)
                .description(description)
                .versionNumber(1)
                .build();

        doc = fileRepository.save(doc);
        auditLogService.log("DOCUMENT_UPLOAD", "ClinicalFile", doc.getId().toString(),
                "Uploaded document: " + file.getOriginalFilename());

        return ApiResponse.created("Document uploaded", ClinicalFileDto.fromEntity(doc));
    }

    @PostMapping("/{id}/new-version")
    @PreAuthorize("hasAuthority('DOCUMENT_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<ClinicalFileDto> uploadNewVersion(
            @PathVariable UUID id,
            @RequestParam("file") MultipartFile file) {

        ClinicalFile parent = fileRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Document", "id", id));

        UUID parentDocId = parent.getParentDocumentId() != null ? parent.getParentDocumentId() : parent.getId();

        Integer maxVersion = fileRepository.findMaxVersionByParentId(parentDocId);
        int nextVersion = (maxVersion != null ? maxVersion : parent.getVersionNumber()) + 1;

        String storedPath = fileStorageService.store(file, "documents");

        ClinicalFile newVersion = ClinicalFile.builder()
                .patient(parent.getPatient())
                .appointment(parent.getAppointment())
                .originalFilename(file.getOriginalFilename())
                .storedPath(storedPath)
                .fileType(file.getContentType())
                .sizeBytes(file.getSize())
                .category(parent.getCategory())
                .documentCategory(parent.getDocumentCategory())
                .description(parent.getDescription())
                .parentDocumentId(parentDocId)
                .versionNumber(nextVersion)
                .build();

        newVersion = fileRepository.save(newVersion);
        auditLogService.log("DOCUMENT_NEW_VERSION", "ClinicalFile", newVersion.getId().toString(),
                "New version v" + nextVersion + " of document " + parentDocId);

        return ApiResponse.created("New version uploaded (v" + nextVersion + ")", ClinicalFileDto.fromEntity(newVersion));
    }

    @GetMapping("/{id}/versions")
    @PreAuthorize("hasAuthority('DOCUMENT_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<List<DocumentVersionDto>> getVersionHistory(@PathVariable UUID id) {
        ClinicalFile doc = fileRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Document", "id", id));

        UUID parentId = doc.getParentDocumentId() != null ? doc.getParentDocumentId() : doc.getId();

        List<DocumentVersionDto> versions = fileRepository.findByParentDocumentIdOrderByVersionNumberDesc(parentId)
                .stream().map(DocumentVersionDto::fromEntity).collect(Collectors.toList());

        // Include the parent itself if it has no parent
        if (doc.getParentDocumentId() == null) {
            versions.add(0, DocumentVersionDto.fromEntity(doc));
        }

        return ApiResponse.success(versions);
    }

    @GetMapping("/patient/{patientId}")
    @PreAuthorize("hasAuthority('DOCUMENT_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<List<ClinicalFileDto>> getDocumentsByPatient(
            @PathVariable UUID patientId,
            @RequestParam(required = false) Boolean archived) {

        List<ClinicalFile> files;
        if (archived != null && !archived) {
            files = fileRepository.findByPatientIdAndArchivedFalseOrderByCreatedAtDesc(patientId);
        } else {
            files = fileRepository.findByPatientIdOrderByCreatedAtDesc(patientId);
        }

        return ApiResponse.success(files.stream().map(ClinicalFileDto::fromEntity).collect(Collectors.toList()));
    }

    @GetMapping("/patient/{patientId}/category/{category}")
    @PreAuthorize("hasAuthority('DOCUMENT_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<List<ClinicalFileDto>> getDocumentsByCategory(
            @PathVariable UUID patientId,
            @PathVariable ClinicalFile.DocumentCategory category) {

        return ApiResponse.success(
                fileRepository.findByPatientIdAndDocumentCategoryOrderByCreatedAtDesc(patientId, category)
                        .stream().map(ClinicalFileDto::fromEntity).collect(Collectors.toList()));
    }

    @PutMapping("/{id}/sign")
    @PreAuthorize("hasAuthority('DOCUMENT_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<ClinicalFileDto> signDocument(@PathVariable UUID id) {
        ClinicalFile doc = fileRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Document", "id", id));

        if (doc.getSignedByUserId() != null) {
            throw new BadRequestException("Document is already signed");
        }

        UUID userId = getCurrentUserId();
        String hash = generateSignatureHash(doc, userId);

        doc.setSignedByUserId(userId);
        doc.setSignatureTimestamp(LocalDateTime.now());
        doc.setSignatureHash(hash);
        doc = fileRepository.save(doc);

        auditLogService.log("DOCUMENT_SIGN", "ClinicalFile", id.toString(), "Document digitally signed");

        return ApiResponse.success("Document signed successfully", ClinicalFileDto.fromEntity(doc));
    }

    @GetMapping("/{id}/verify")
    @PreAuthorize("hasAuthority('DOCUMENT_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<Boolean> verifySignature(@PathVariable UUID id) {
        ClinicalFile doc = fileRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Document", "id", id));

        if (doc.getSignatureHash() == null) {
            return ApiResponse.success("Document is not signed", false);
        }

        String expectedHash = generateSignatureHash(doc, doc.getSignedByUserId());
        boolean valid = expectedHash.equals(doc.getSignatureHash());

        return ApiResponse.success(valid ? "Signature is valid" : "Signature verification failed", valid);
    }

    @PutMapping("/{id}/archive")
    @PreAuthorize("hasAuthority('DOCUMENT_DELETE') or hasRole('SUPER_ADMIN')")
    public ApiResponse<ClinicalFileDto> archiveDocument(@PathVariable UUID id) {
        ClinicalFile doc = fileRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Document", "id", id));

        doc.setArchived(true);
        doc = fileRepository.save(doc);

        auditLogService.log("DOCUMENT_ARCHIVE", "ClinicalFile", id.toString(), "Document archived");

        return ApiResponse.success("Document archived", ClinicalFileDto.fromEntity(doc));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('DOCUMENT_DELETE') or hasRole('SUPER_ADMIN')")
    public ApiResponse<Void> deleteDocument(@PathVariable UUID id) {
        ClinicalFile doc = fileRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Document", "id", id));

        doc.softDelete();
        fileRepository.save(doc);

        auditLogService.log("DOCUMENT_DELETE", "ClinicalFile", id.toString(), "Document soft-deleted");

        return ApiResponse.success("Document deleted", null);
    }

    @GetMapping("/{id}/download")
    @PreAuthorize("hasAuthority('DOCUMENT_VIEW') or hasRole('SUPER_ADMIN')")
    public ResponseEntity<Resource> downloadDocument(@PathVariable UUID id) {
        ClinicalFile doc = fileRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Document", "id", id));

        Resource resource = fileStorageService.loadAsResource(doc.getStoredPath());

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + doc.getOriginalFilename() + "\"")
                .contentType(MediaType.parseMediaType(doc.getFileType()))
                .body(resource);
    }

    private String generateSignatureHash(ClinicalFile doc, UUID userId) {
        try {
            String data = doc.getId().toString() + "|" + doc.getStoredPath() + "|" +
                          doc.getSizeBytes() + "|" + userId.toString();
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(data.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (Exception e) {
            throw new RuntimeException("Failed to generate signature hash", e);
        }
    }

    private UUID getCurrentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof CustomUserDetails) {
            return ((CustomUserDetails) auth.getPrincipal()).getId();
        }
        throw new SecurityException("Unable to determine current user");
    }
}
