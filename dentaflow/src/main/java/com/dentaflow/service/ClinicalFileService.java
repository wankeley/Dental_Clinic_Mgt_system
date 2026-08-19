package com.dentaflow.service;

import com.dentaflow.audit.AuditLogService;
import com.dentaflow.domain.appointment.Appointment;
import com.dentaflow.domain.clinical.ClinicalFile;
import com.dentaflow.domain.patient.Patient;
import com.dentaflow.dto.ClinicalFileDto;
import com.dentaflow.exception.BadRequestException;
import com.dentaflow.exception.ResourceNotFoundException;
import com.dentaflow.file.FileStorageService;
import com.dentaflow.repository.AppointmentRepository;
import com.dentaflow.repository.ClinicalFileRepository;
import com.dentaflow.repository.PatientRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ClinicalFileService {

    private final FileStorageService fileStorageService;
    private final ClinicalFileRepository clinicalFileRepository;
    private final PatientRepository patientRepository;
    private final AppointmentRepository appointmentRepository;
    private final AuditLogService auditLogService;

    @Transactional
    public ClinicalFileDto uploadClinicalFile(MultipartFile file, UUID patientId, UUID appointmentId, ClinicalFile.FileCategory category) {
        return uploadClinicalFile(file, patientId, appointmentId, category, null);
    }

    @Transactional
    public ClinicalFileDto uploadClinicalFile(MultipartFile file, UUID patientId, UUID appointmentId, ClinicalFile.FileCategory category, com.dentaflow.domain.clinical.ClinicalNote clinicalNote) {
        
        // Custom validaton for DICOM / Images
        String contentType = file.getContentType();
        String originalFilename = file.getOriginalFilename();
        
        if (contentType == null) throw new BadRequestException("Unknown file type");
        
        boolean isDicom = originalFilename != null && originalFilename.toLowerCase().endsWith(".dcm") 
                || contentType.equals("application/dicom");
        boolean isImage = contentType.startsWith("image/");
        boolean isPdf = contentType.equals("application/pdf");

        if (!isDicom && !isImage && !isPdf) {
            throw new BadRequestException("Invalid clinical file format. Allowed: Images, PDF, DICOM (.dcm)");
        }

        Patient patient = patientRepository.findById(patientId)
                .orElseThrow(() -> new ResourceNotFoundException("Patient", "id", patientId));

        Appointment appointment = null;
        if (appointmentId != null) {
            appointment = appointmentRepository.findById(appointmentId).orElse(null);
        }

        // Store via Phase 1 reliable file storage
        String storedPath = fileStorageService.store(file, "clinical");

        ClinicalFile clinicalFile = ClinicalFile.builder()
                .patient(patient)
                .appointment(appointment)
                .originalFilename(originalFilename)
                .storedPath(storedPath)
                .fileType(isDicom ? "application/dicom" : contentType)
                .sizeBytes(file.getSize())
                .category(category)
                .clinicalNote(clinicalNote)
                .build();

        clinicalFile = clinicalFileRepository.save(clinicalFile);
        
        auditLogService.log("CLINICAL_FILE_UPLOAD", "ClinicalFile", clinicalFile.getId().toString(), 
                "Uploaded " + category + " for patient " + patient.getFullName());

        return ClinicalFileDto.fromEntity(clinicalFile);
    }

    @Transactional(readOnly = true)
    public Resource downloadClinicalFile(UUID fileId) {
        ClinicalFile clinicalFile = clinicalFileRepository.findById(fileId)
                .orElseThrow(() -> new ResourceNotFoundException("ClinicalFile", "id", fileId));

        auditLogService.log("CLINICAL_FILE_DOWNLOAD", "ClinicalFile", clinicalFile.getId().toString(), 
                "Downloaded " + clinicalFile.getOriginalFilename());

        return fileStorageService.loadAsResource(clinicalFile.getStoredPath());
    }

    @Transactional(readOnly = true)
    public List<ClinicalFileDto> getFilesByPatientId(String patientId) {
        try {
            UUID patientUuid = UUID.fromString(patientId);
            List<ClinicalFile> files = clinicalFileRepository.findByPatientIdOrderByCreatedAtDesc(patientUuid);
            return files.stream()
                    .map(ClinicalFileDto::fromEntity)
                    .collect(Collectors.toList());
        } catch (IllegalArgumentException e) {
            throw new ResourceNotFoundException("Patient", "id", patientId);
        }
    }
}
