package com.dentaflow.dto;

import com.dentaflow.domain.clinical.ClinicalFile;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ClinicalFileDto {
    private UUID id;
    private String originalFilename;
    private String fileType;
    private long sizeBytes;
    private ClinicalFile.FileCategory category;
    private LocalDateTime createdAt;
    private String storedPath;

    // Document Management fields
    private int versionNumber;
    private UUID parentDocumentId;
    private ClinicalFile.DocumentCategory documentCategory;
    private UUID signedByUserId;
    private LocalDateTime signatureTimestamp;
    private boolean hasSignature;
    private String description;
    private boolean archived;

    public static ClinicalFileDto fromEntity(ClinicalFile entity) {
        if (entity == null) {
            return null;
        }
        return ClinicalFileDto.builder()
                .id(entity.getId())
                .originalFilename(entity.getOriginalFilename())
                .fileType(entity.getFileType())
                .sizeBytes(entity.getSizeBytes())
                .category(entity.getCategory())
                .createdAt(entity.getCreatedAt())
                .storedPath(entity.getStoredPath())
                .versionNumber(entity.getVersionNumber())
                .parentDocumentId(entity.getParentDocumentId())
                .documentCategory(entity.getDocumentCategory())
                .signedByUserId(entity.getSignedByUserId())
                .signatureTimestamp(entity.getSignatureTimestamp())
                .hasSignature(entity.getSignatureHash() != null)
                .description(entity.getDescription())
                .archived(entity.isArchived())
                .build();
    }
}
