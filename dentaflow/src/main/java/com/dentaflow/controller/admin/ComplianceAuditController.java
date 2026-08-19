package com.dentaflow.controller.admin;

import com.dentaflow.audit.AuditLog;
import com.dentaflow.audit.AuditLogService;
import com.dentaflow.dto.ApiResponse;
import com.dentaflow.service.admin.AuditService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/admin/compliance")
@RequiredArgsConstructor
@Slf4j
public class ComplianceAuditController {

    private final AuditService auditService;
    private final AuditLogService auditLogService;

    private static final DateTimeFormatter CSV_TIMESTAMP_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    // ─────────────────────────────────────────────────────────────────────────
    // CSV EXPORT
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * GET /api/admin/compliance/export/csv
     *
     * Generates a CSV dump of the 1 000 most recent audit log entries and
     * returns the raw CSV string in the response body.
     */
    @GetMapping("/export/csv")
    @PreAuthorize("hasAuthority('REPORT_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<String> exportCsv() {
        Page<AuditLog> logs = auditLogService.getAll(PageRequest.of(0, 1000));

        StringBuilder csv = new StringBuilder();
        csv.append("ID,Action,EntityType,EntityId,Username,IPAddress,Timestamp,Details\n");

        for (AuditLog entry : logs.getContent()) {
            csv.append(escapeCsv(entry.getId() != null ? entry.getId().toString() : ""))
               .append(',')
               .append(escapeCsv(entry.getAction()))
               .append(',')
               .append(escapeCsv(entry.getEntityType()))
               .append(',')
               .append(escapeCsv(entry.getEntityId()))
               .append(',')
               .append(escapeCsv(entry.getUsername()))
               .append(',')
               .append(escapeCsv(entry.getIpAddress()))
               .append(',')
               .append(escapeCsv(
                       entry.getTimestamp() != null
                               ? entry.getTimestamp().format(CSV_TIMESTAMP_FORMAT)
                               : ""))
               .append(',')
               .append(escapeCsv(entry.getDetails()))
               .append('\n');
        }

        log.info("CSV audit export generated — {} rows", logs.getNumberOfElements());
        return ApiResponse.success(
                "CSV export generated (" + logs.getNumberOfElements() + " records)",
                csv.toString());
    }

    // ─────────────────────────────────────────────────────────────────────────
    // PDF EXPORT (stub)
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * GET /api/admin/compliance/export/pdf
     *
     * PDF export is not yet implemented.  Returns a descriptive message so
     * callers know the feature is planned but not available.
     */
    @GetMapping("/export/pdf")
    @PreAuthorize("hasAuthority('REPORT_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<String> exportPdf() {
        return ApiResponse.<String>builder()
                .success(false)
                .status(501)
                .message("PDF export not yet implemented")
                .data(null)
                .build();
    }

    // ─────────────────────────────────────────────────────────────────────────
    // COMPLIANCE SUMMARY
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * GET /api/admin/compliance/summary
     *
     * Returns a high-level compliance summary:
     * <ul>
     *   <li>{@code totalLogs}   — total number of audit log entries ever recorded</li>
     *   <li>{@code topActions}  — action → count breakdown from the 100 most recent entries</li>
     *   <li>{@code topUsers}    — top 5 most active users from the 100 most recent entries</li>
     * </ul>
     */
    @GetMapping("/summary")
    @PreAuthorize("hasAuthority('REPORT_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<Map<String, Object>> getSummary() {
        // Use a single-record page just to read the totalElements metadata cheaply
        long totalLogs = auditLogService.getAll(PageRequest.of(0, 1)).getTotalElements();

        // Fetch the 100 most recent entries for the breakdown statistics
        List<AuditLog> recent = auditLogService.getAll(PageRequest.of(0, 100)).getContent();

        // Action breakdown: action name → count
        Map<String, Long> topActions = recent.stream()
                .collect(Collectors.groupingBy(AuditLog::getAction, Collectors.counting()))
                .entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        Map.Entry::getValue,
                        (e1, e2) -> e1,
                        LinkedHashMap::new));

        // Top 5 most active users by log-entry count
        Map<String, Long> topUsers = recent.stream()
                .collect(Collectors.groupingBy(AuditLog::getUsername, Collectors.counting()))
                .entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(5)
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        Map.Entry::getValue,
                        (e1, e2) -> e1,
                        LinkedHashMap::new));

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalLogs", totalLogs);
        summary.put("topActions", topActions);
        summary.put("topUsers", topUsers);

        return ApiResponse.success(summary);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // HELPERS
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Escapes a single CSV field value:
     * <ul>
     *   <li>Null/blank → empty string, unquoted</li>
     *   <li>Contains comma, double-quote, or newline → wrap in double-quotes and
     *       escape embedded double-quotes by doubling them</li>
     * </ul>
     */
    private String escapeCsv(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        boolean needsQuoting = value.contains(",")
                || value.contains("\"")
                || value.contains("\n")
                || value.contains("\r");
        if (needsQuoting) {
            return '"' + value.replace("\"", "\"\"") + '"';
        }
        return value;
    }
}
