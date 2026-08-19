package com.dentaflow.service.admin;

import com.dentaflow.audit.AuditLog;
import com.dentaflow.audit.AuditLogService;
import com.dentaflow.domain.user.User;
import com.dentaflow.dto.AuditLogDto;
import com.dentaflow.exception.ResourceNotFoundException;
import com.dentaflow.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuditService {

    private final AuditLogService auditLogService;
    private final UserRepository userRepository;

    /**
     * Fetches a filtered, paginated page of audit logs.
     * Priority: username > action > entityType > all.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getAuditLogs(String username, String action,
                                             String entityType, int page, int size) {

        PageRequest pageable = PageRequest.of(page, size);
        Page<AuditLog> pageResult;

        if (username != null && !username.isBlank()) {
            pageResult = auditLogService.getByUsername(username.trim(), pageable);
        } else if (action != null && !action.isBlank()) {
            pageResult = auditLogService.getByAction(action.trim(), pageable);
        } else if (entityType != null && !entityType.isBlank()) {
            pageResult = auditLogService.getByEntityType(entityType.trim(), pageable);
        } else {
            pageResult = auditLogService.getAll(pageable);
        }

        List<AuditLogDto> content = pageResult.getContent().stream()
                .map(AuditLogDto::fromEntity)
                .collect(Collectors.toList());

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("content", content);
        result.put("page", pageResult.getNumber());
        result.put("size", pageResult.getSize());
        result.put("totalElements", pageResult.getTotalElements());
        result.put("totalPages", pageResult.getTotalPages());
        return result;
    }

    /**
     * Builds an activity summary for a specific user:
     * - Total audit actions recorded
     * - Breakdown of actions by type
     * - Timestamp of last activity
     * - 10 most recent audit log entries
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getUserActivitySummary(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));

        String username = user.getUsername();

        // Fetch up to 50 most recent logs for this user
        Page<AuditLog> recentPage = auditLogService.getByUsername(
                username, PageRequest.of(0, 50));
        List<AuditLog> logs = recentPage.getContent();

        // Total actions ever recorded (full page total)
        long totalActions = recentPage.getTotalElements();

        // Breakdown by action type
        Map<String, Long> actionBreakdown = logs.stream()
                .collect(Collectors.groupingBy(AuditLog::getAction, Collectors.counting()));

        // Most recent timestamp (list is already ordered desc by timestamp)
        LocalDateTime lastActivity = logs.isEmpty() ? null : logs.get(0).getTimestamp();

        // Return only the 10 most recent entries in the summary
        List<AuditLogDto> recentLogs = logs.stream()
                .limit(10)
                .map(AuditLogDto::fromEntity)
                .collect(Collectors.toList());

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("userId", userId);
        summary.put("username", username);
        summary.put("fullName", user.getFullName());
        summary.put("totalActions", totalActions);
        summary.put("actionBreakdown", actionBreakdown);
        summary.put("lastActivity", lastActivity);
        summary.put("recentLogs", recentLogs);
        return summary;
    }
}
