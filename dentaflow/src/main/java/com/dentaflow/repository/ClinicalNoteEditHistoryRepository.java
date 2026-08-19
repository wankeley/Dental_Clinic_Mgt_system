package com.dentaflow.repository;

import com.dentaflow.domain.clinical.ClinicalNoteEditHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface ClinicalNoteEditHistoryRepository extends JpaRepository<ClinicalNoteEditHistory, UUID> {

    /**
     * Find all edit history entries for a clinical note, ordered newest first.
     */
    List<ClinicalNoteEditHistory> findByClinicalNoteIdOrderByEditedAtDesc(UUID clinicalNoteId);

    /**
     * Find all edit history entries for a clinical note, ordered chronologically.
     */
    List<ClinicalNoteEditHistory> findByClinicalNoteIdOrderByEditedAtAsc(UUID clinicalNoteId);

    /**
     * Count how many edits have been made to a clinical note.
     */
    long countByClinicalNoteId(UUID clinicalNoteId);
}
