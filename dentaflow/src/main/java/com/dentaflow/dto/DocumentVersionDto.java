package com.dentaflow.dto;

import com.dentaflow.domain.clinical.ClinicalFile;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.UUID;

@Data
@Builder
public class DocumentVersionDto {
    private UUID id;
    private int versionNumber;
    private String originalFilename;
    private String fileType;
    private long sizeBytes;
    private LocalDateTime createdAt;
    private String createdBy;
    private UUID signedByUserId;
    private LocalDateTime signatureTimestamp;
    private boolean verified;

    public static DocumentVersionDto fromEntity(ClinicalFile entity) {
        return DocumentVersionDto.builder()
                .id(entity.getId())
                .versionNumber(entity.getVersionNumber())
                .originalFilename(entity.getOriginalFilename())
                .fileType(entity.getFileType())
                .sizeBytes(entity.getSizeBytes())
                .createdAt(entity.getCreatedAt())
                .createdBy(entity.getCreatedBy())
                .signedByUserId(entity.getSignedByUserId())
                .signatureTimestamp(entity.getSignatureTimestamp())
                .verified(entity.getSignatureHash() != null)
                .build();
    }
}
