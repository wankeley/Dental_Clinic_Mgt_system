package com.dentaflow.dto.admin;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.UUID;

@Data
@Builder
public class StaffActivitySlot {
    private UUID userId;
    private String username;
    private String roleName;
    private boolean isAccountActive;

    // Realtime Activity fields
    private LocalDateTime lastLoginTime;
    private int auditActionsLast24Hours;
    private String lastActionDescription;
}
