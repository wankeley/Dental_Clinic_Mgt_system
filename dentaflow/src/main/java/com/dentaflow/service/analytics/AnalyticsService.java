package com.dentaflow.service.analytics;

import com.dentaflow.domain.appointment.Appointment;

import com.dentaflow.domain.billing.Payment;
import com.dentaflow.domain.billing.Invoice;
import com.dentaflow.dto.analytics.ClinicKpiReport;
import com.dentaflow.repository.PatientRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Arrays;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Collections;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AnalyticsService {

    private final EntityManager entityManager;
    private final PatientRepository patientRepository;

    public ClinicKpiReport generateDashboardKpis(String dateRange) {
        LocalDateTime[] dateRangeBounds = calculateDateRange(dateRange);
        LocalDateTime rangeStart = dateRangeBounds[0];
        LocalDateTime rangeEnd = dateRangeBounds[1];

        // 1. Total Active Patients — use repository to avoid JPQL inheritance mapping issues
        long totalActivePatients = patientRepository.countByDeletedAtIsNull();

        // 2. New Patients in Actual Current Month
        LocalDateTime currentMonthStart = LocalDate.now()
                .with(TemporalAdjusters.firstDayOfMonth())
                .atStartOfDay();
        LocalDateTime nextMonthStart = currentMonthStart
                .toLocalDate()
                .plusMonths(1)
                .atStartOfDay();

        long newPatientsThisMonth = patientRepository
                .countByCreatedAtBetweenAndDeletedAtIsNull(currentMonthStart, nextMonthStart);



        // 4. Revenue in Date Range (based on invoice grand totals created in period, like billing.html)
        // This matches the billing dashboard which shows committed revenue (SENT + PARTIAL + PAID)
        BigDecimal monthlyRevenue = entityManager.createQuery(
                "SELECT COALESCE(SUM(inv.grandTotal), 0) FROM Invoice inv " +
                "WHERE inv.createdAt >= :rangeStart AND inv.createdAt <= :rangeEnd " +
                "AND inv.status NOT IN (:excluded) AND inv.deletedAt IS NULL", BigDecimal.class)
                .setParameter("rangeStart", rangeStart)
                .setParameter("rangeEnd", rangeEnd)
                .setParameter("excluded", List.of(Invoice.Status.DRAFT, Invoice.Status.CANCELLED))
                .getSingleResult();

        // Calculate previous period revenue for growth percentage
        LocalDateTime[] prevPeriodBounds = calculatePreviousPeriod(dateRange);
        BigDecimal previousMonthRevenue = entityManager.createQuery(
                "SELECT COALESCE(SUM(inv.grandTotal), 0) FROM Invoice inv " +
                "WHERE inv.createdAt >= :rangeStart AND inv.createdAt <= :rangeEnd " +
                "AND inv.status NOT IN (:excluded) AND inv.deletedAt IS NULL", BigDecimal.class)
                .setParameter("rangeStart", prevPeriodBounds[0])
                .setParameter("rangeEnd", prevPeriodBounds[1])
                .setParameter("excluded", List.of(Invoice.Status.DRAFT, Invoice.Status.CANCELLED))
                .getSingleResult();

        // Calculate growth percentage
        double revenueGrowthPercentage = 0.0;
        if (previousMonthRevenue.compareTo(BigDecimal.ZERO) > 0) {
            revenueGrowthPercentage = monthlyRevenue.subtract(previousMonthRevenue)
                    .divide(previousMonthRevenue, 4, java.math.RoundingMode.HALF_UP)
                    .multiply(new BigDecimal(100))
                    .doubleValue();
        }

        // 4b. Generate Revenue Trend based on date range
        List<BigDecimal> revenueTrend = generateRevenueTrend(rangeStart, rangeEnd, dateRange);

        // 4c. Revenue by Treatment Category mapped from Invoice Items in date range
        List<BigDecimal> categoryRevenue = new ArrayList<>();
        String[][] categoryKeywords = {
            {"%restor%", "%fill%", "%crown%", "%bridge%", "%implant%", "%root canal%", "%endo%", "%decay%"}, // Restorative
            {"%prevent%", "%clean%", "%exam%", "%x-ray%", "%fluoride%", "%sealant%", "%scale%", "%prophy%", "%consult%"}, // Preventive
            {"%ortho%", "%braces%", "%aligner%", "%retainer%", "%invisalign%"}, // Orthodontics
            {"%surg%", "%extract%", "%wisdom%", "%graft%", "%excision%"}, // Oral Surgery
            {"%cosmet%", "%whiten%", "%veneer%", "%bleach%", "%smile%"} // Cosmetic
        };
        
        BigDecimal totalMappedRevenue = BigDecimal.ZERO;

        for (String[] kws : categoryKeywords) {
            StringBuilder queryBuilder = new StringBuilder(
                "SELECT COALESCE(SUM(i.unitPrice * i.quantity), 0) FROM InvoiceItem i " +
                "JOIN i.invoice inv WHERE ("
            );
            
            for (int j = 0; j < kws.length; j++) {
                queryBuilder.append("LOWER(i.description) LIKE :kw").append(j);
                if (j < kws.length - 1) queryBuilder.append(" OR ");
            }
            queryBuilder.append(") AND inv.createdAt >= :rangeStart AND inv.createdAt <= :rangeEnd " +
                "AND inv.status NOT IN (:excluded) " +
                "AND i.deletedAt IS NULL AND inv.deletedAt IS NULL");
                
            var query = entityManager.createQuery(queryBuilder.toString(), BigDecimal.class)
                .setParameter("rangeStart", rangeStart)
                .setParameter("rangeEnd", rangeEnd)
                .setParameter("excluded", List.of(Invoice.Status.DRAFT, Invoice.Status.CANCELLED));
                
            for (int j = 0; j < kws.length; j++) {
                query.setParameter("kw" + j, kws[j]);
            }
            
            BigDecimal catSum = query.getSingleResult();
            if (catSum == null) catSum = BigDecimal.ZERO;
            categoryRevenue.add(catSum);
            totalMappedRevenue = totalMappedRevenue.add(catSum);
        }

        // Add any remaining unmapped revenue to Preventive as a graceful fallback so data isn't lost
        if (monthlyRevenue.compareTo(totalMappedRevenue) > 0) {
            BigDecimal unmapped = monthlyRevenue.subtract(totalMappedRevenue);
            categoryRevenue.set(1, categoryRevenue.get(1).add(unmapped));
        }

        // 5. No-Show Rate in Date Range
        Long totalAppointmentsInRange = entityManager.createQuery(
                "SELECT COUNT(a) FROM Appointment a WHERE a.startTime >= :rangeStart AND a.startTime < :rangeEnd AND a.deletedAt IS NULL", Long.class)
                .setParameter("rangeStart", rangeStart)
                .setParameter("rangeEnd", rangeEnd)
                .getSingleResult();

        Long noShowCount = entityManager.createQuery(
                "SELECT COUNT(a) FROM Appointment a WHERE a.status = :status AND a.startTime >= :rangeStart AND a.startTime < :rangeEnd AND a.deletedAt IS NULL", Long.class)
                .setParameter("status", Appointment.Status.NO_SHOW)
                .setParameter("rangeStart", rangeStart)
                .setParameter("rangeEnd", rangeEnd)
                .getSingleResult();

        double noShowRate = totalAppointmentsInRange > 0 ?
                (double) noShowCount / totalAppointmentsInRange * 100 : 0.0;

        // 6. Provider Performance Tracking in Date Range
        List<String> providerLabels = new ArrayList<>();
        List<Long> providerCompleted = new ArrayList<>();
        List<Long> providerPending = new ArrayList<>();
        List<BigDecimal> providerRevenue = new ArrayList<>();

        List<Object[]> providers = entityManager.createQuery(
                "SELECT u.id, u.firstName, u.lastName, " +
                "  SUM(CASE WHEN a.status = :completed THEN 1 ELSE 0 END), " +
                "  SUM(CASE WHEN a.status = :scheduled THEN 1 ELSE 0 END) " +
                "FROM Appointment a JOIN a.dentist u " +
                "WHERE a.startTime >= :rangeStart AND a.startTime < :rangeEnd AND a.deletedAt IS NULL AND u.deletedAt IS NULL " +
                "GROUP BY u.id, u.firstName, u.lastName " +
                "ORDER BY SUM(CASE WHEN a.status = :completed THEN 1 ELSE 0 END) DESC", Object[].class)
                .setParameter("completed", Appointment.Status.COMPLETED)
                .setParameter("scheduled", Appointment.Status.SCHEDULED)
                .setParameter("rangeStart", rangeStart)
                .setParameter("rangeEnd", rangeEnd)
                .getResultList();

        for (Object[] row : providers) {
            UUID id = (UUID) row[0];
            providerLabels.add("Dr. " + row[1] + " " + row[2]);
            providerCompleted.add(((Number) row[3]).longValue());
            providerPending.add(((Number) row[4]).longValue());

            // Query revenue by matching invoice appointment to dentist's appointments
            // Uses approved invoices (SENT, PARTIAL, PAID) for the current month
            LocalDate revenueMonthStart = LocalDate.now().with(TemporalAdjusters.firstDayOfMonth());
            LocalDate revenueMonthEnd = LocalDate.now().with(TemporalAdjusters.lastDayOfMonth());
            
            BigDecimal revenue = entityManager.createQuery(
                "SELECT COALESCE(SUM(inv.grandTotal), 0) FROM Invoice inv " +
                "WHERE (" +
                "  inv.appointment.id IN (" +
                "    SELECT a.id FROM Appointment a WHERE a.dentist.id = :dentistId " +
                "    AND a.startTime >= :rangeStart AND a.startTime < :rangeEnd AND a.deletedAt IS NULL" +
                "  ) " +
                "  OR (" +
                "    inv.appointment IS NULL AND inv.createdBy = (SELECT u.username FROM User u WHERE u.id = :dentistId)" +
                "  )" +
                ") AND inv.createdAt >= :monthStart AND inv.createdAt <= :monthEnd " +
                "AND inv.status NOT IN (:excluded) AND inv.deletedAt IS NULL", BigDecimal.class)
                .setParameter("dentistId", id)
                .setParameter("rangeStart", rangeStart)
                .setParameter("rangeEnd", rangeEnd)
                .setParameter("monthStart", revenueMonthStart.atStartOfDay())
                .setParameter("monthEnd", revenueMonthEnd.atTime(23, 59, 59))
                .setParameter("excluded", List.of(Invoice.Status.DRAFT, Invoice.Status.CANCELLED))
                .getSingleResult();
            providerRevenue.add(revenue != null ? revenue : BigDecimal.ZERO);
        }

        // New Phase 5 Metrics
        

        // Procedures total (count from Invoice Items linked to non-cancelled invoices)
        Long proceduresTotalRaw = entityManager.createQuery(
                "SELECT COALESCE(SUM(i.quantity), 0) FROM InvoiceItem i JOIN i.invoice inv " +
                "WHERE inv.createdAt >= :rangeStart AND inv.createdAt <= :rangeEnd " +
                "AND inv.status != :draft AND inv.status != :cancelled AND i.deletedAt IS NULL AND inv.deletedAt IS NULL", Long.class)
                .setParameter("rangeStart", rangeStart)
                .setParameter("rangeEnd", rangeEnd)
                .setParameter("draft", Invoice.Status.DRAFT)
                .setParameter("cancelled", Invoice.Status.CANCELLED)
                .getSingleResult();
        int proceduresTotal = proceduresTotalRaw != null ? proceduresTotalRaw.intValue() : 0;

        // X-Ray counts (count specific keywords inside Invoice Items)
        Long xRayCountRaw = entityManager.createQuery(
                "SELECT COALESCE(SUM(i.quantity), 0) FROM InvoiceItem i JOIN i.invoice inv " +
                "WHERE (LOWER(i.description) LIKE '%x-ray%' OR LOWER(i.description) LIKE '%radiograph%' " +
                "OR LOWER(i.description) LIKE '%cbct%' OR LOWER(i.description) LIKE '%bitewing%') " +
                "AND inv.createdAt >= :rangeStart AND inv.createdAt <= :rangeEnd " +
                "AND inv.status != :draft AND inv.status != :cancelled AND i.deletedAt IS NULL AND inv.deletedAt IS NULL", Long.class)
                .setParameter("rangeStart", rangeStart)
                .setParameter("rangeEnd", rangeEnd)
                .setParameter("draft", Invoice.Status.DRAFT)
                .setParameter("cancelled", Invoice.Status.CANCELLED)
                .getSingleResult();
        int invoicedXRays = xRayCountRaw != null ? xRayCountRaw.intValue() : 0;
        
        // Count of COMPLETED appointments marked as xRayOnly
        Long appointmentXRayRaw = entityManager.createQuery(
                "SELECT COUNT(a) FROM Appointment a WHERE a.xRayOnly = true AND a.startTime >= :rangeStart " +
                "AND a.startTime < :rangeEnd AND a.status = :completed AND a.deletedAt IS NULL", Long.class)
                .setParameter("rangeStart", rangeStart)
                .setParameter("rangeEnd", rangeEnd)
                .setParameter("completed", Appointment.Status.COMPLETED)
                .getSingleResult();
        int apptXRays = appointmentXRayRaw != null ? appointmentXRayRaw.intValue() : 0;

        // Count of uploaded clinical X-Ray files
        Long fileXRayRaw = entityManager.createQuery(
                "SELECT COUNT(f) FROM ClinicalFile f WHERE f.category = :category AND f.createdAt >= :rangeStart " +
                "AND f.createdAt <= :rangeEnd AND f.archived = false", Long.class)
                .setParameter("category", com.dentaflow.domain.clinical.ClinicalFile.FileCategory.XRAY)
                .setParameter("rangeStart", rangeStart)
                .setParameter("rangeEnd", rangeEnd)
                .getSingleResult();
        int fileXRays = fileXRayRaw != null ? fileXRayRaw.intValue() : 0;

        // Combined overall count
        int xRayCount = invoicedXRays + apptXRays + fileXRays;
        int externalXRayCount = 0; // Deprecated and removed from frontend
        
        // Monthly visits and daily breakdown
        Long monthlyVisitsRaw = entityManager.createQuery(
                "SELECT COUNT(a) FROM Appointment a WHERE a.startTime >= :rangeStart AND a.startTime < :rangeEnd " +
                "AND a.status = :completed AND a.deletedAt IS NULL", Long.class)
                .setParameter("rangeStart", rangeStart)
                .setParameter("rangeEnd", rangeEnd)
                .setParameter("completed", Appointment.Status.COMPLETED)
                .getSingleResult();
        int monthlyVisits = monthlyVisitsRaw != null ? monthlyVisitsRaw.intValue() : 0;
        
        long daysInRange = java.time.temporal.ChronoUnit.DAYS.between(rangeStart, rangeEnd);
        double avgPatientsPerDay = daysInRange > 0 ? (double) monthlyVisits / daysInRange : 0.0;
        
        // Query daily breakdowns natively or via code. We'll do a simple list aggregation
        List<Object[]> dailyData = entityManager.createQuery(
                "SELECT CAST(a.startTime AS date), COUNT(a) FROM Appointment a " +
                "WHERE a.startTime >= :rangeStart AND a.startTime < :rangeEnd " +
                "AND a.status = :completed AND a.deletedAt IS NULL GROUP BY CAST(a.startTime AS date) ORDER BY CAST(a.startTime AS date)", Object[].class)
                .setParameter("rangeStart", rangeStart)
                .setParameter("rangeEnd", rangeEnd)
                .setParameter("completed", Appointment.Status.COMPLETED)
                .getResultList();
                
        Map<String, Integer> dailyVisitBreakdown = new LinkedHashMap<>();
        for (Object[] row : dailyData) {
            String day = row[0].toString();
            Integer cnt = ((Number) row[1]).intValue();
            dailyVisitBreakdown.put(day, cnt);
        }
        
        // Average treatment duration calculation using Appointment completed bounds
        Double avgDurationRaw = entityManager.createQuery(
                "SELECT AVG(TIMESTAMPDIFF(SECOND, a.treatmentStartTime, a.treatmentEndTime)) / 60.0 " +
                "FROM Appointment a WHERE a.treatmentStartTime IS NOT NULL AND a.treatmentEndTime IS NOT NULL " +
                "AND a.startTime >= :rangeStart AND a.startTime < :rangeEnd AND a.deletedAt IS NULL", Double.class)
                .setParameter("rangeStart", rangeStart)
                .setParameter("rangeEnd", rangeEnd)
                .getSingleResult();
        double avgDuration = avgDurationRaw != null ? avgDurationRaw : 0.0;

        // Inventory Valuation & Thresholds
        Long inventoryValuationRaw = entityManager.createQuery(
                "SELECT COALESCE(SUM(b.currentQuantity * b.inventoryItem.reorderThreshold), 0) FROM InventoryBatch b " +
                "WHERE b.currentQuantity > 0", Long.class)
                .getSingleResult();
        BigDecimal currentInventoryValuation = BigDecimal.valueOf(inventoryValuationRaw != null ? inventoryValuationRaw : 0L);

        Long itemsBelowThresholdRaw = entityManager.createQuery(
                "SELECT COUNT(i) FROM InventoryItem i WHERE " +
                "(SELECT COALESCE(SUM(b.currentQuantity), 0) FROM InventoryBatch b WHERE b.inventoryItem = i AND b.deletedAt IS NULL) < i.reorderThreshold " +
                "AND i.deletedAt IS NULL", Long.class)
                .getSingleResult();
        int itemsBelowThreshold = itemsBelowThresholdRaw != null ? itemsBelowThresholdRaw.intValue() : 0;

        // 30-day no show rate (Phase 2)
        LocalDateTime thirtyDaysAgo = LocalDateTime.now().minusDays(30);
        Long totalAppts30Days = entityManager.createQuery(
                "SELECT COUNT(a) FROM Appointment a WHERE a.startTime >= :thirtyDaysAgo AND a.deletedAt IS NULL", Long.class)
                .setParameter("thirtyDaysAgo", thirtyDaysAgo)
                .getSingleResult();
        Long noShowAppts30Days = entityManager.createQuery(
                "SELECT COUNT(a) FROM Appointment a WHERE a.status = :status AND a.startTime >= :thirtyDaysAgo AND a.deletedAt IS NULL", Long.class)
                .setParameter("status", Appointment.Status.NO_SHOW)
                .setParameter("thirtyDaysAgo", thirtyDaysAgo)
                .getSingleResult();
        double thirtyDayNoShowRate = totalAppts30Days > 0 ? (double) noShowAppts30Days / totalAppts30Days * 100.0 : 0.0;

        // Fetch diagnosis summaries from VisitSummary
        List<String> rawDiagnoses = entityManager.createQuery(
                "SELECT v.diagnosisSummary FROM VisitSummary v WHERE v.createdAt >= :rangeStart " +
                "AND v.createdAt <= :rangeEnd AND v.diagnosisSummary IS NOT NULL AND v.diagnosisSummary <> ''", String.class)
                .setParameter("rangeStart", rangeStart)
                .setParameter("rangeEnd", rangeEnd)
                .getResultList();

        // Also fetch from ClinicalNote for complete coverage
        List<String> rawClinicalNotes = entityManager.createQuery(
                "SELECT c.diagnosis FROM ClinicalNote c WHERE c.createdAt >= :rangeStart " +
                "AND c.createdAt <= :rangeEnd AND c.diagnosis IS NOT NULL AND c.diagnosis <> ''", String.class)
                .setParameter("rangeStart", rangeStart)
                .setParameter("rangeEnd", rangeEnd)
                .getResultList();

        List<String> combined = new ArrayList<>();
        combined.addAll(rawDiagnoses);
        combined.addAll(rawClinicalNotes);

        java.util.Map<String, Long> freq = new java.util.HashMap<>();
        for (String diag : combined) {
            if (diag == null) continue;
            String lower = diag.toLowerCase();
            String category = "Other / General Examination";
            
            if (lower.contains("caries") || lower.contains("decay") || lower.contains("cavity") || lower.contains("carious")) {
                category = "Dental Caries (Tooth Decay)";
            } else if (lower.contains("pulpitis")) {
                category = "Pulpitis (Nerve Inflammation)";
            } else if (lower.contains("periodontitis") || lower.contains("gingivitis") || lower.contains("gum disease") || lower.contains("periodontal")) {
                category = "Periodontal / Gum Disease";
            } else if (lower.contains("abscess") || lower.contains("infection")) {
                category = "Dental Abscess / Infection";
            } else if (lower.contains("fracture") || lower.contains("broken") || lower.contains("cracked")) {
                category = "Tooth Fracture / Trauma";
            } else if (lower.contains("impact") || lower.contains("wisdom")) {
                category = "Impacted / Wisdom Teeth";
            } else if (lower.contains("malocclusion") || lower.contains("crowding") || lower.contains("ortho")) {
                category = "Malocclusion / Crowding";
            } else if (lower.contains("retained root") || lower.contains("root stump")) {
                category = "Retained Roots";
            } else if (lower.contains("routine") || lower.contains("checkup") || lower.contains("scaling") || lower.contains("clean")) {
                category = "Routine Checkup / Scaling";
            } else {
                String clean = diag.trim();
                if (clean.length() > 30) {
                    clean = clean.substring(0, 30) + "...";
                }
                category = clean.isEmpty() ? "Other" : clean;
            }
            freq.put(category, freq.getOrDefault(category, 0L) + 1);
        }

        // Sort by frequency descending and pick top 5
        List<java.util.Map.Entry<String, Long>> sorted = new ArrayList<>(freq.entrySet());
        sorted.sort((a, b) -> b.getValue().compareTo(a.getValue()));

        List<String> topDiagnosesLabels = new ArrayList<>();
        List<Long> topDiagnosesCounts = new ArrayList<>();
        for (int i = 0; i < Math.min(5, sorted.size()); i++) {
            topDiagnosesLabels.add(sorted.get(i).getKey());
            topDiagnosesCounts.add(sorted.get(i).getValue());
        }
        
        // Top Referral Sources
        List<Object[]> referralData = entityManager.createQuery(
                "SELECT p.referralSource, COUNT(p) FROM Patient p WHERE p.referralSource IS NOT NULL " +
                "AND p.referralSource <> '' AND p.deletedAt IS NULL GROUP BY p.referralSource ORDER BY COUNT(p) DESC", Object[].class)
                .setMaxResults(5)
                .getResultList();

        List<String> topReferralLabels = new ArrayList<>();
        List<Long> topReferralCounts = new ArrayList<>();
        for (Object[] row : referralData) {
            topReferralLabels.add(row[0].toString());
            topReferralCounts.add((Long) row[1]);
        }

        // Average treatment completion days
        Double avgCompletionDays = entityManager.createQuery(
                "SELECT AVG(TIMESTAMPDIFF(SECOND, a.startTime, a.treatmentEndTime)) / 86400.0 " +
                "FROM Appointment a WHERE a.treatmentEndTime IS NOT NULL AND a.startTime IS NOT NULL " +
                "AND a.status = :completed AND a.deletedAt IS NULL", Double.class)
                .setParameter("completed", Appointment.Status.COMPLETED)
                .getSingleResult();
        double averageTreatmentCompletionDays = avgCompletionDays != null ? avgCompletionDays : 0.0;

        // Treatments pending approval (invoices pending receptionist approval)
        Long pendingApproval = entityManager.createQuery(
                "SELECT COUNT(i) FROM Invoice i WHERE i.status = :status AND i.deletedAt IS NULL", Long.class)
                .setParameter("status", Invoice.Status.PENDING)
                .getSingleResult();

        return ClinicKpiReport.builder()
                .monthlyRevenue(monthlyRevenue)
                .previousMonthRevenue(previousMonthRevenue)
                .revenueGrowthPercentage(revenueGrowthPercentage)
                .revenueTrend(revenueTrend)
                .categoryRevenue(categoryRevenue)
                .providerLabels(providerLabels)
                .providerCompleted(providerCompleted)
                .providerPending(providerPending)
                .providerRevenue(providerRevenue)
                .totalActivePatients((int) totalActivePatients)
                .newPatientsThisMonth((int) newPatientsThisMonth)
                .avgPatientsPerDay(avgPatientsPerDay)
                .monthlyVisits(monthlyVisits)
                .dailyVisitBreakdown(dailyVisitBreakdown)
                .averageTreatmentCompletionDays(averageTreatmentCompletionDays)
                .averageTreatmentDurationMinutes(avgDuration)
                .treatmentsPendingApproval(pendingApproval.intValue())
                .proceduresTotal(proceduresTotal)
                .xRayCount(xRayCount)
                .externalXRayCount(externalXRayCount)
                .topDiagnosesLabels(topDiagnosesLabels)
                .topDiagnosesCounts(topDiagnosesCounts)
                .topReferralLabels(topReferralLabels)
                .topReferralCounts(topReferralCounts)
                .currentInventoryValuation(currentInventoryValuation)
                .itemsBelowThreshold(itemsBelowThreshold)
                .thirtyDayNoShowRate(thirtyDayNoShowRate)
                .build();
    }

    private LocalDateTime[] calculateDateRange(String dateRange) {
        LocalDateTime end = LocalDateTime.now();
        LocalDateTime start;
        switch (dateRange.toUpperCase()) {
            case "TODAY":
                start = LocalDate.now().atStartOfDay();
                break;
            case "YESTERDAY":
                start = LocalDate.now().minusDays(1).atStartOfDay();
                end = LocalDate.now().atStartOfDay().minusSeconds(1);
                break;
            case "LAST_7_DAYS":
                start = LocalDate.now().minusDays(7).atStartOfDay();
                break;
            case "LAST_30_DAYS":
            default:
                start = LocalDate.now().minusDays(30).atStartOfDay();
                break;
            case "THIS_MONTH":
                start = LocalDate.now().with(TemporalAdjusters.firstDayOfMonth()).atStartOfDay();
                break;
            case "LAST_MONTH":
                start = LocalDate.now().minusMonths(1).with(TemporalAdjusters.firstDayOfMonth()).atStartOfDay();
                end = LocalDate.now().minusMonths(1).with(TemporalAdjusters.lastDayOfMonth()).atTime(23, 59, 59);
                break;
        }
        return new LocalDateTime[]{start, end};
    }

    private LocalDateTime[] calculatePreviousPeriod(String dateRange) {
        LocalDateTime[] bounds = calculateDateRange(dateRange);
        LocalDateTime start = bounds[0];
        LocalDateTime end = bounds[1];
        long seconds = java.time.Duration.between(start, end).toSeconds();
        if (seconds <= 0) seconds = 86400 * 30; // fallback
        return new LocalDateTime[]{start.minusSeconds(seconds), start.minusSeconds(1)};
    }

    private List<BigDecimal> generateRevenueTrend(LocalDateTime start, LocalDateTime end, String dateRange) {
        List<BigDecimal> trend = new ArrayList<>();
        int intervals = dateRange.toUpperCase().equals("LAST_7_DAYS") ? 7 : 30;
        long durationSec = java.time.Duration.between(start, end).toSeconds();
        long stepSec = durationSec / intervals;
        
        for (int i = 0; i < intervals; i++) {
            LocalDateTime stepStart = start.plusSeconds(i * stepSec);
            LocalDateTime stepEnd = stepStart.plusSeconds(stepSec);
            BigDecimal val = entityManager.createQuery(
                    "SELECT COALESCE(SUM(inv.grandTotal), 0) FROM Invoice inv " +
                    "WHERE inv.createdAt >= :s AND inv.createdAt < :e " +
                    "AND inv.status NOT IN (:excluded) AND inv.deletedAt IS NULL", BigDecimal.class)
                    .setParameter("s", stepStart)
                    .setParameter("e", stepEnd)
                    .setParameter("excluded", List.of(Invoice.Status.DRAFT, Invoice.Status.CANCELLED))
                    .getSingleResult();
            trend.add(val);
        }
        return trend;
    }
}