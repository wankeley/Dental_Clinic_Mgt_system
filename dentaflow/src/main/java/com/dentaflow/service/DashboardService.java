package com.dentaflow.service;

import com.dentaflow.domain.appointment.Appointment;
import com.dentaflow.domain.billing.Invoice;
import com.dentaflow.dto.DashboardStatsDto;
import com.dentaflow.repository.PatientRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;

@Service
@RequiredArgsConstructor
public class DashboardService {

    private final PatientRepository patientRepository;
    private final EntityManager entityManager;

    @Transactional(readOnly = true)
    public DashboardStatsDto getStats() {
        long totalPatients = patientRepository.countByDeletedAtIsNull();

        LocalDateTime monthStart = LocalDate.now()
                .with(TemporalAdjusters.firstDayOfMonth())
                .atStartOfDay();
        LocalDateTime nextMonthStart = monthStart.toLocalDate().plusMonths(1).atStartOfDay();
        long newPatientsThisMonth = patientRepository
                .countByCreatedAtBetweenAndDeletedAtIsNull(monthStart, nextMonthStart);

        LocalDateTime thirtyDaysAgo = LocalDateTime.now().minusDays(30);
        Long totalAppts30Days = entityManager.createQuery(
                        "SELECT COUNT(a) FROM Appointment a WHERE a.startTime >= :since AND a.deletedAt IS NULL",
                        Long.class)
                .setParameter("since", thirtyDaysAgo)
                .getSingleResult();
        Long noShowAppts30Days = entityManager.createQuery(
                        "SELECT COUNT(a) FROM Appointment a WHERE a.status = :status " +
                                "AND a.startTime >= :since AND a.deletedAt IS NULL",
                        Long.class)
                .setParameter("status", Appointment.Status.NO_SHOW)
                .setParameter("since", thirtyDaysAgo)
                .getSingleResult();

        long noShowsLast30Days = noShowAppts30Days != null ? noShowAppts30Days : 0L;
        long total30 = totalAppts30Days != null ? totalAppts30Days : 0L;
        int noShowRate = total30 > 0
                ? (int) Math.round((double) noShowsLast30Days / total30 * 100)
                : 0;

        Long pendingApproval = entityManager.createQuery(
                        "SELECT COUNT(i) FROM Invoice i WHERE i.status = :status AND i.deletedAt IS NULL",
                        Long.class)
                .setParameter("status", Invoice.Status.PENDING)
                .getSingleResult();

        LocalDateTime todayStart = LocalDate.now().atStartOfDay();
        LocalDateTime tomorrowStart = todayStart.plusDays(1);

        Long totalToday = entityManager.createQuery(
                        "SELECT COUNT(a) FROM Appointment a WHERE a.startTime >= :start " +
                                "AND a.startTime < :end AND a.deletedAt IS NULL",
                        Long.class)
                .setParameter("start", todayStart)
                .setParameter("end", tomorrowStart)
                .getSingleResult();
        Long completedToday = entityManager.createQuery(
                        "SELECT COUNT(a) FROM Appointment a WHERE a.status = :status " +
                                "AND a.startTime >= :start AND a.startTime < :end AND a.deletedAt IS NULL",
                        Long.class)
                .setParameter("status", Appointment.Status.COMPLETED)
                .setParameter("start", todayStart)
                .setParameter("end", tomorrowStart)
                .getSingleResult();

        long completedCount = completedToday != null ? completedToday : 0L;
        long todayTotal = totalToday != null ? totalToday : 0L;
        int completionRate = todayTotal > 0
                ? (int) Math.round((double) completedCount / todayTotal * 100)
                : 0;

        return DashboardStatsDto.builder()
                .totalPatients(totalPatients)
                .newPatientsThisMonth(newPatientsThisMonth)
                .noShowsLast30Days(noShowsLast30Days)
                .noShowRate(noShowRate)
                .pendingApprovalCount(pendingApproval != null ? pendingApproval : 0L)
                .completionRate(completionRate)
                .completedToday(completedCount)
                .build();
    }
}
