package com.dentaflow.repository;

import com.dentaflow.domain.scheduling.TimeOff;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Repository
public interface TimeOffRepository extends JpaRepository<TimeOff, UUID> {

    List<TimeOff> findByUserIdAndStatusOrderByStartDateDesc(UUID userId, TimeOff.Status status);

    List<TimeOff> findByStatusOrderByStartDateAsc(TimeOff.Status status);

    List<TimeOff> findByUserIdAndDeletedAtIsNullOrderByStartDateDesc(UUID userId);

    @Query("SELECT CASE WHEN COUNT(t) > 0 THEN true ELSE false END FROM TimeOff t " +
           "WHERE t.user.id = :userId AND t.status = 'APPROVED' AND t.deletedAt IS NULL " +
           "AND t.startDate <= :endDate AND t.endDate >= :startDate")
    boolean existsApprovedOverlapping(@Param("userId") UUID userId,
                                      @Param("startDate") LocalDate startDate,
                                      @Param("endDate") LocalDate endDate);

    @Query("SELECT t FROM TimeOff t WHERE t.user.id = :userId AND t.status = 'APPROVED' " +
           "AND t.deletedAt IS NULL AND t.startDate <= :date AND t.endDate >= :date")
    List<TimeOff> findApprovedTimeOffOnDate(@Param("userId") UUID userId, @Param("date") LocalDate date);
}
