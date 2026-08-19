package com.dentaflow.repository;

import com.dentaflow.domain.appointment.SystemEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Repository
public interface SystemEventRepository extends JpaRepository<SystemEvent, UUID> {
    
    List<SystemEvent> findByStartTimeBetweenOrderByStartTimeAsc(LocalDateTime start, LocalDateTime end);

    @Query("SELECT CASE WHEN COUNT(e) > 0 THEN true ELSE false END FROM SystemEvent e " +
           "WHERE e.resource.id = :resourceId AND e.deletedAt IS NULL " +
           "AND ((e.startTime < :endTime AND e.endTime > :startTime))")
    boolean existsConflictingEvent(@Param("resourceId") Long resourceId,
                                   @Param("startTime") LocalDateTime startTime,
                                   @Param("endTime") LocalDateTime endTime);
}
