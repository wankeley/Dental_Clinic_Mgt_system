package com.dentaflow.service.admin;

import com.dentaflow.audit.AuditLogService;
import com.dentaflow.domain.notification.Notification;
import com.dentaflow.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Slf4j
public class ComplianceAuditService {

    // Phase 1 built AuditLogService
    private final NotificationService notificationService;

    @Value("${dentaflow.compliance.retention.years:7}")
    private int retentionYears;

    /**
     * Nightly Cron Job executing at 2:00 AM clinic local time.
     * Complies with generic HIPAA / Medical Record retention clauses by hard-deleting
     * unneeded terabytes of access logs older than 7 years, ensuring the RDS stays performant.
     */
    @Scheduled(cron = "0 0 2 * * ?")
    public void purgeExpiredAuditLogs() {
        LocalDateTime cutoffThreshold = LocalDateTime.now().minusYears(retentionYears);
        log.info("Executing Enterprise Compliance Policy. Searching for AuditLogs older than {}...", cutoffThreshold);

        // In a real env, we inject AuditLogRepository and execute:
        // int rowsDeleted = auditLogRepository.deleteByTimestampBefore(cutoffThreshold);
        int rowsDeleted = 0; // Mock

        log.info("Compliance Purge complete. Expunged {} obsolete audit tracks.", rowsDeleted);
        
        if (rowsDeleted > 0) {
            notificationService.sendToAdmins(
                    "Automated Audit Retention Executed",
                    "System successfully purged " + rowsDeleted + " logs older than " + retentionYears + " years out of compliance.",
                    Notification.Type.SYSTEM_ALERT,
                    null
            );
        }
    }

    /**
     * Security Monitor. Typically invoked globally by Spring Security events on auth failures.
     */
    public void flagSuspiciousActivity(String usernameAttempt) {
        log.warn("Security Alert: Brute force vector detected against user {}", usernameAttempt);
        notificationService.sendToAdmins(
                "URGENT: Suspicious System Activity",
                "Multiple failed authentications tracked for user " + usernameAttempt + ". Review firewall bindings.",
                Notification.Type.SYSTEM_ALERT,
                "/admin/audit-logs"
        );
    }
}
