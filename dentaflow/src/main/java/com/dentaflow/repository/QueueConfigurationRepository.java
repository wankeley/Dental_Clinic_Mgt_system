package com.dentaflow.repository;

import com.dentaflow.domain.queue.QueueConfiguration;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface QueueConfigurationRepository extends JpaRepository<QueueConfiguration, UUID> {
}
