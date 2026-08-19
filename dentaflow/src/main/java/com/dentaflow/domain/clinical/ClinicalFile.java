package com.dentaflow.domain.clinical;

import com.dentaflow.domain.appointment.Appointment;
import com.dentaflow.domain.common.BaseEntity;
import com.dentaflow.domain.patient.Patient;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "clinical_files")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ClinicalFile extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "patient_id", nullable = false)
    private Patient patient;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "appointment_id")
    private Appointment appointment; // Optional: File might be taken outside an appointment context

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "clinical_note_id")
    private ClinicalNote clinicalNote; // Links back to clinical note attachment

    @NotBlank
    @Column(nullable = false, length = 200)
    private String originalFilename;

    @NotBlank
    @Column(nullable = false, length = 255)
    private String storedPath; // e.g., "xrays/UUID.dcm"

    @NotBlank
    @Column(nullable = false, length = 50)
    private String fileType; // image/jpeg, application/dicom

    @Column(nullable = false)
    private long sizeBytes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    @Builder.Default
    private FileCategory category = FileCategory.DOCUMENT;

    // ── Versioning ──

    @Column(name = "version_number")
    @Builder.Default
    private int versionNumber = 1;

    @Column(name = "parent_document_id")
    private UUID parentDocumentId; // Points to original document for version chains

    // ── Enhanced Categorization ──

    @Enumerated(EnumType.STRING)
    @Column(name = "document_category", length = 30)
    private DocumentCategory documentCategory;

    // ── Digital Signature ──

    @Column(name = "signed_by_user_id")
    private UUID signedByUserId;

    @Column(name = "signature_timestamp")
    private LocalDateTime signatureTimestamp;

    @Column(name = "signature_hash", length = 64)
    private String signatureHash; // SHA-256 hash for integrity verification

    // ── Metadata ──

    @Column(length = 500)
    private String description;

    @Column(name = "is_archived")
    @Builder.Default
    private boolean archived = false;

    public enum FileCategory {
        XRAY, INTRAORAL_PHOTO, LAB_RESULT, CONSENT_FORM, DOCUMENT
    }

    public enum DocumentCategory {
        INSURANCE_CARD, PATIENT_ID, REFERRAL_LETTER, LAB_ORDER, LAB_RESULT,
        CONSENT_FORM, TREATMENT_PLAN_DOC, CORRESPONDENCE, IMAGING_REPORT, OTHER
    }
}

