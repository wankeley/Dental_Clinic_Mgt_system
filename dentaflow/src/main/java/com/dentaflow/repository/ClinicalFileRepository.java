package com.dentaflow.repository;

import com.dentaflow.domain.clinical.ClinicalFile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface ClinicalFileRepository extends JpaRepository<ClinicalFile, UUID> {
    List<ClinicalFile> findByPatientId(UUID patientId);
    List<ClinicalFile> findByAppointmentId(UUID appointmentId);

    @Query("SELECT f FROM ClinicalFile f WHERE f.patient.id = :patientId ORDER BY f.createdAt DESC")
    List<ClinicalFile> findByPatientIdOrderByCreatedAtDesc(@Param("patientId") UUID patientId);

    // Document Management queries
    List<ClinicalFile> findByParentDocumentIdOrderByVersionNumberDesc(UUID parentDocumentId);

    @Query("SELECT f FROM ClinicalFile f WHERE f.patient.id = :patientId " +
           "AND f.documentCategory = :category AND f.deletedAt IS NULL ORDER BY f.createdAt DESC")
    List<ClinicalFile> findByPatientIdAndDocumentCategoryOrderByCreatedAtDesc(
            @Param("patientId") UUID patientId,
            @Param("category") ClinicalFile.DocumentCategory category);

    @Query("SELECT f FROM ClinicalFile f WHERE f.patient.id = :patientId " +
           "AND f.archived = false AND f.deletedAt IS NULL ORDER BY f.createdAt DESC")
    List<ClinicalFile> findByPatientIdAndArchivedFalseOrderByCreatedAtDesc(@Param("patientId") UUID patientId);

    @Query("SELECT f FROM ClinicalFile f WHERE f.patient.id = :patientId AND f.deletedAt IS NULL " +
           "AND (f.parentDocumentId IS NULL OR f.id = f.parentDocumentId) ORDER BY f.createdAt DESC")
    List<ClinicalFile> findLatestVersionsByPatientId(@Param("patientId") UUID patientId);

    @Query("SELECT MAX(f.versionNumber) FROM ClinicalFile f WHERE f.parentDocumentId = :parentId AND f.deletedAt IS NULL")
    Integer findMaxVersionByParentId(@Param("parentId") UUID parentId);
}
