package com.dentaflow.controller.admin;

import com.dentaflow.dto.ApiResponse;
import com.dentaflow.service.admin.AuditService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin/audit")
@RequiredArgsConstructor
public class AuditController {

    private final AuditService auditService;

    /**
     * GET /api/admin/audit/logs
     *
     * Returns a paginated list of audit log entries, optionally filtered by
     * username, action, or entityType. Only one filter is applied at a time
     * (priority: username > action > entityType > all).
     *
     * @param username   optional — filter logs belonging to a specific user
     * @param action     optional — filter logs by action type (e.g. USER_CREATED)
     * @param entityType optional — filter logs by entity type (e.g. User, Patient)
     * @param page       zero-based page index (default 0)
     * @param size       number of records per page (default 20)
     */
    @GetMapping("/logs")
    @PreAuthorize("hasAuthority('REPORT_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<Map<String, Object>> getAuditLogs(
            @RequestParam(required = false) String username,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String entityType,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        Map<String, Object> result = auditService.getAuditLogs(
                username, action, entityType, page, size);

        return ApiResponse.success(result);
    }

    /**
     * GET /api/admin/audit/users/{userId}/activity
     *
     * Returns an activity summary for a specific user, including:
     * - Total number of audit actions
     * - Breakdown of actions by type
     * - Timestamp of last recorded activity
     * - 10 most recent audit log entries
     */
    @GetMapping("/users/{userId}/activity")
    @PreAuthorize("hasAuthority('REPORT_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<Map<String, Object>> getUserActivitySummary(
            @PathVariable UUID userId) {

        Map<String, Object> summary = auditService.getUserActivitySummary(userId);
        return ApiResponse.success(summary);
    }
}
