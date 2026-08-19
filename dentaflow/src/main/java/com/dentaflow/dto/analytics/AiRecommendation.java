package com.dentaflow.dto.analytics;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class AiRecommendation {
    private String category; // "SCHEDULING", "CLINICAL", "INVENTORY"
    private String title;
    private String description;
    private String suggestedAction; // e.g., "BOOK_NOW", "ADD_TO_PLAN", "REORDER"
    private Double confidenceScore; // 0.0 to 1.0 ranking for the suggestion
    private Object payload; // Can hold IDs or dates depending on context, like a List of CDT codes or a LocalDate
}
