package com.dentaflow.repository;

import com.dentaflow.domain.CdtKeyword;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CdtKeywordRepository extends JpaRepository<CdtKeyword, Long> {
}