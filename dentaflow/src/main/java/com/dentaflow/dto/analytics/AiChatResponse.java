package com.dentaflow.dto.analytics;

import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
@Builder
public class AiChatResponse {
    private String message; // Natural language response
    private List<AiRecommendation> recommendations; // Suggested actions
    private String actionType; // INVENTORY | CLINICAL | SCHEDULING | KPI | HELP
    private Map<String, Object> metadata; // Additional context (itemId, appointmentId, etc.)
}
