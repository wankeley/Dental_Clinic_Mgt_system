package com.dentaflow.controller.analytics;

import com.dentaflow.domain.appointment.Appointment;
import com.dentaflow.dto.ApiResponse;
import com.dentaflow.dto.analytics.AiChatResponse;
import com.dentaflow.dto.analytics.AiRecommendation;
import com.dentaflow.repository.PatientRepository;
import com.dentaflow.service.analytics.AiClinicalDiagnosticEngine;
import com.dentaflow.service.analytics.AiPredictiveRestockingEngine;
import com.dentaflow.service.analytics.AiSchedulingEngine;
import com.dentaflow.service.analytics.AnalyticsService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

// @RestController
// @RequestMapping("/api/ai/copilot")
@RequiredArgsConstructor
@Slf4j
public class AiCopilotController {

    private final AiClinicalDiagnosticEngine clinicalDiagnosticEngine;
    private final AiPredictiveRestockingEngine predictiveRestockingEngine;
    private final AiSchedulingEngine schedulingEngine;
    private final AnalyticsService analyticsService;
    private final PatientRepository patientRepository;

    @PostMapping("/chat")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<AiChatResponse> chat(@RequestBody AiChatRequest request) {
        String message = request.getMessage().toLowerCase();
        
        log.info("AI Copilot received: {}", request.getMessage());

        // Intelligent Context Missing Interceptor
        boolean hasPatientContext = request.getContext() != null && 
                                   request.getContext().get("patientId") != null && 
                                   !request.getContext().get("patientId").toString().isEmpty() &&
                                   !request.getContext().get("patientId").toString().equals("null");

        boolean isPatientSpecific = message.contains("his") || message.contains("her") || 
                                    message.contains("this patient") || message.contains("a patient") || 
                                    message.contains("rx") || message.contains("prescription") || 
                                    message.contains("x-ray") || message.contains("treatment history");

        if (!hasPatientContext && isPatientSpecific && !message.contains("how many") && !message.contains("count")) {
             return ApiResponse.success("Context required", AiChatResponse.builder()
                    .message("I need to know which patient you are asking about! Please open a patient's profile first, or use the Patient list to find them.")
                    .recommendations(List.of(
                            AiRecommendation.builder()
                                    .category("NAVIGATION")
                                    .title("👥 Go to Patient Search")
                                    .description("Search the database for the specific patient.")
                                    .suggestedAction("VIEW_PATIENTS")
                                    .confidenceScore(1.0)
                                    .build()
                    ))
                    .actionType("HELP")
                    .metadata(new HashMap<>())
                    .build());
        }

        // Keyword-based routing (no LLM required)
        if (message.contains("inventory") || message.contains("stock") || message.contains("supply") || 
            message.contains("shortage") || message.contains("equipment") || message.contains("material") || 
            message.contains("restock") || message.contains("order") || message.contains("running low") || 
            message.contains("depleted") || message.contains("buy")) {
            return routeToInventory();
        } else if (message.contains("note") || message.contains("analyze") || message.contains("symptom") || 
                   message.contains("pain") || message.contains("cavity") || message.contains("bleeding") ||
                   message.contains("diagnosis") || message.contains("treatment") || message.contains("procedure") || 
                   message.contains("x-ray") || message.contains("exam") || message.contains("tooth") || 
                   message.contains("teeth") || message.contains("gums") || message.contains("swelling") || 
                   message.contains("infection") || message.contains("medication") || message.contains("prescription") || 
                   message.contains("rx")) {
            return routeToClinical(request.getMessage());
        } else if (message.contains("schedule") || message.contains("slot") || message.contains("appointment") || 
                   message.contains("urgent") || message.contains("book") || message.contains("calendar") || 
                   message.contains("availab") || message.contains("cancel") || message.contains("reschedule") || 
                   message.contains("visit") || message.contains("time") || message.contains("busy") || 
                   message.contains("free")) {
            return routeToScheduling();
        } else if (message.contains("revenue") || message.contains("billing") || message.contains("payment") || 
                   message.contains("kpi") || message.contains("finance") || message.contains("financial") || 
                   message.contains("income") || message.contains("profit") || message.contains("loss") || 
                   message.contains("invoice") || message.contains("receipt") || message.contains("charge") || 
                   message.contains("cost") || message.contains("performance") || message.contains("metric") || 
                   message.contains("report") || message.contains("dashboard") || message.contains("earnings")) {
            return routeToKpi();
        } else if (message.contains("patient") || message.contains("how many") || message.contains("people") || 
                   message.contains("client") || message.contains("records") || message.contains("user") || 
                   message.contains("population")) {
            return routeToPatients();
        } else {
            return routeToHelp();
        }
    }

    private ApiResponse<AiChatResponse> routeToInventory() {
        log.info("AI: Routing to Inventory Engine");
        List<AiRecommendation> recommendations = predictiveRestockingEngine.predictStockouts();
        
        AiChatResponse response = AiChatResponse.builder()
                .message("Analyzing inventory burn rates and predicting stockouts...")
                .recommendations(recommendations)
                .actionType("INVENTORY")
                .metadata(Map.of(
                        "itemCount", recommendations.size(),
                        "criticalItems", recommendations.stream().filter(r -> r.getConfidenceScore() > 0.8).count()
                ))
                .build();
        
        return ApiResponse.success("Inventory analysis complete", response);
    }

    private ApiResponse<AiChatResponse> routeToClinical(String noteText) {
        log.info("AI: Routing to Clinical Diagnostic Engine");
        List<AiRecommendation> recommendations = clinicalDiagnosticEngine.analyzeNoteText(noteText);
        
        AiChatResponse response = AiChatResponse.builder()
                .message("Analyzing clinical note for potential CDT codes and treatment recommendations...")
                .recommendations(recommendations)
                .actionType("CLINICAL")
                .metadata(Map.of(
                        "procedureCount", recommendations.size(),
                        "confidenceThreshold", 0.75
                ))
                .build();
        
        return ApiResponse.success("Clinical analysis complete", response);
    }

    private ApiResponse<AiChatResponse> routeToScheduling() {
        log.info("AI: Routing to Scheduling Engine");
        // Default to URGENT priority for scheduling queries
        List<AiRecommendation> recommendations = schedulingEngine.suggestNextBestSlots(Appointment.Priority.URGENT);
        
        AiChatResponse response = AiChatResponse.builder()
                .message("Scanning appointment calendar for available slots...")
                .recommendations(recommendations)
                .actionType("SCHEDULING")
                .metadata(Map.of(
                        "slotsFound", recommendations.size(),
                        "searchRange", "7 days"
                ))
                .build();
        
        return ApiResponse.success("Scheduling analysis complete", response);
    }

    private ApiResponse<AiChatResponse> routeToKpi() {
        log.info("AI: Routing to KPI/Analytics");
        var kpiData = analyticsService.generateDashboardKpis("LAST_30_DAYS");
        
        AiChatResponse response = AiChatResponse.builder()
                .message("Retrieving practice KPI metrics for the last 30 days...")
                .recommendations(List.of(
                        AiRecommendation.builder()
                                .category("KPI")
                                .title("📊 Practice Performance Summary")
                                .description("Monthly revenue: " + kpiData.getMonthlyRevenue() + 
                                        " | Active Patients: " + kpiData.getTotalActivePatients() +
                                        " | No-Show Rate: " + String.format("%.1f", kpiData.getThirtyDayNoShowRate()) + "%")
                                .suggestedAction("VIEW_DASHBOARD")
                                .confidenceScore(1.0)
                                .build()
                ))
                .actionType("KPI")
                .metadata(Map.of(
                        "revenue", kpiData.getMonthlyRevenue(),
                        "activePatients", kpiData.getTotalActivePatients(),
                        "noShowRate", kpiData.getThirtyDayNoShowRate()
                ))
                .build();
        
        return ApiResponse.success("KPI data retrieved", response);
    }

    private ApiResponse<AiChatResponse> routeToPatients() {
        log.info("AI: Routing to Patient Analytics");
        long patientCount = patientRepository.count();
        
        AiChatResponse response = AiChatResponse.builder()
                .message("Retrieving patient statistics...")
                .recommendations(List.of(
                        AiRecommendation.builder()
                                .category("PATIENT")
                                .title("👥 Active Patient Count")
                                .description("You currently have " + patientCount + " active patients in the system")
                                .suggestedAction("VIEW_PATIENTS")
                                .confidenceScore(1.0)
                                .build()
                ))
                .actionType("HELP")
                .metadata(Map.of("activePatients", patientCount))
                .build();
        
        return ApiResponse.success("Patient count retrieved", response);
    }

    private ApiResponse<AiChatResponse> routeToHelp() {
        log.info("AI: Routing to Help");
        AiChatResponse response = AiChatResponse.builder()
                .message("I can help you with the following:")
                .recommendations(List.of(
                        AiRecommendation.builder()
                                .category("HELP")
                                .title("📊 Inventory Analysis")
                                .description("Ask: 'Any inventory shortages?' or 'Predict stockouts'")
                                .suggestedAction("HELP")
                                .confidenceScore(1.0)
                                .build(),
                        AiRecommendation.builder()
                                .category("HELP")
                                .title("🏥 Clinical Analysis")
                                .description("Ask: 'Analyze this clinical note' and paste the note")
                                .suggestedAction("HELP")
                                .confidenceScore(1.0)
                                .build(),
                        AiRecommendation.builder()
                                .category("HELP")
                                .title("📅 Scheduling")
                                .description("Ask: 'Find an urgent appointment slot' or 'Schedule'")
                                .suggestedAction("HELP")
                                .confidenceScore(1.0)
                                .build(),
                        AiRecommendation.builder()
                                .category("HELP")
                                .title("💰 KPI & Revenue")
                                .description("Ask: 'Show me revenue' or 'KPI summary'")
                                .suggestedAction("HELP")
                                .confidenceScore(1.0)
                                .build()
                ))
                .actionType("HELP")
                .metadata(new HashMap<>())
                .build();
        
        return ApiResponse.success("Help topics retrieved", response);
    }

    @Data
    public static class AiChatRequest {
        private String message;
        private Map<String, Object> context; // Can include patientId, page, etc.
    }
}
