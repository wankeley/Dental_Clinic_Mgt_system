package com.dentaflow.service.analytics;

import com.dentaflow.domain.CdtKeyword;
import com.dentaflow.dto.analytics.AiRecommendation;
import com.dentaflow.repository.CdtKeywordRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// @Service
@RequiredArgsConstructor
@Slf4j
public class AiClinicalDiagnosticEngine {

    private final CdtKeywordRepository cdtKeywordRepository;

    private static final Map<String, String> CDT_KEYWORD_MAP = new HashMap<>();

    @PostConstruct
    private void loadCdtKeywords() {
        // Load hardcoded dental keywords as baseline
        loadDefaultKeywords();
        
        // Override/supplement with database keywords if available
        log.info("Loading CDT keywords from the database...");
        try {
            List<CdtKeyword> keywords = cdtKeywordRepository.findAll();
            for (CdtKeyword keyword : keywords) {
                CDT_KEYWORD_MAP.put(keyword.getPhrase().toLowerCase(), keyword.getCdtCode());
            }
            log.info("Loaded {} CDT keywords from database (total map size: {})", keywords.size(), CDT_KEYWORD_MAP.size());
        } catch (Exception e) {
            log.warn("Could not load CDT keywords from database, using defaults only: {}", e.getMessage());
        }
    }

    private void loadDefaultKeywords() {
        // Pain & symptoms
        CDT_KEYWORD_MAP.put("toothache", "D0140 (Limited Oral Evaluation)");
        CDT_KEYWORD_MAP.put("tooth pain", "D0140 (Limited Oral Evaluation)");
        CDT_KEYWORD_MAP.put("sharp pain", "D0140 (Limited Oral Evaluation)");
        CDT_KEYWORD_MAP.put("sensitivity", "D9910 (Desensitizing Treatment)");
        CDT_KEYWORD_MAP.put("cold sensitivity", "D9910 (Desensitizing Treatment)");
        CDT_KEYWORD_MAP.put("hot sensitivity", "D9910 (Desensitizing Treatment)");
        
        // Decay / caries / cavities
        CDT_KEYWORD_MAP.put("cavity", "D2391 (Resin-Based Composite - One Surface)");
        CDT_KEYWORD_MAP.put("caries", "D2391 (Resin-Based Composite - One Surface)");
        CDT_KEYWORD_MAP.put("decay", "D2391 (Resin-Based Composite - One Surface)");
        CDT_KEYWORD_MAP.put("deep caries", "D2393 (Resin-Based Composite - Three Surfaces)");
        CDT_KEYWORD_MAP.put("filling", "D2391 (Resin-Based Composite - One Surface)");
        CDT_KEYWORD_MAP.put("composite", "D2391 (Resin-Based Composite - One Surface)");
        CDT_KEYWORD_MAP.put("restoration", "D2393 (Resin-Based Composite - Three Surfaces)");
        
        // Root canal / endodontic
        CDT_KEYWORD_MAP.put("root canal", "D3310 (Root Canal - Anterior)");
        CDT_KEYWORD_MAP.put("pulpitis", "D3310 (Root Canal - Anterior)");
        CDT_KEYWORD_MAP.put("irreversible pulpitis", "D3310 (Root Canal - Anterior)");
        CDT_KEYWORD_MAP.put("necrotic", "D3310 (Root Canal - Anterior)");
        CDT_KEYWORD_MAP.put("abscess", "D7510 (Incision & Drainage of Abscess)");
        CDT_KEYWORD_MAP.put("periapical", "D3310 (Root Canal - Anterior)");
        
        // Extraction
        CDT_KEYWORD_MAP.put("extraction", "D7140 (Simple Extraction)");
        CDT_KEYWORD_MAP.put("extract", "D7140 (Simple Extraction)");
        CDT_KEYWORD_MAP.put("mobility", "D7140 (Simple Extraction)");
        CDT_KEYWORD_MAP.put("non-restorable", "D7140 (Simple Extraction)");
        CDT_KEYWORD_MAP.put("impacted", "D7240 (Surgical Extraction - Impacted)");
        CDT_KEYWORD_MAP.put("wisdom tooth", "D7240 (Surgical Extraction - Impacted)");
        
        // Periodontal / gum disease
        CDT_KEYWORD_MAP.put("bleeding gums", "D4341 (Scaling & Root Planing)");
        CDT_KEYWORD_MAP.put("bleeding", "D4341 (Scaling & Root Planing)");
        CDT_KEYWORD_MAP.put("gingivitis", "D4341 (Scaling & Root Planing)");
        CDT_KEYWORD_MAP.put("periodontitis", "D4341 (Scaling & Root Planing)");
        CDT_KEYWORD_MAP.put("bone loss", "D4341 (Scaling & Root Planing)");
        CDT_KEYWORD_MAP.put("deep pocket", "D4341 (Scaling & Root Planing)");
        CDT_KEYWORD_MAP.put("gum recession", "D4341 (Scaling & Root Planing)");
        CDT_KEYWORD_MAP.put("calculus", "D1110 (Prophylaxis - Adult)");
        CDT_KEYWORD_MAP.put("tartar", "D1110 (Prophylaxis - Adult)");
        CDT_KEYWORD_MAP.put("plaque", "D1110 (Prophylaxis - Adult)");
        
        // Prophylaxis / cleaning
        CDT_KEYWORD_MAP.put("cleaning", "D1110 (Prophylaxis - Adult)");
        CDT_KEYWORD_MAP.put("prophylaxis", "D1110 (Prophylaxis - Adult)");
        CDT_KEYWORD_MAP.put("routine cleaning", "D1110 (Prophylaxis - Adult)");
        CDT_KEYWORD_MAP.put("fluoride", "D1206 (Topical Fluoride Varnish)");
        
        // Crown / prosthetics
        CDT_KEYWORD_MAP.put("crown", "D2740 (Crown - Porcelain/Ceramic)");
        CDT_KEYWORD_MAP.put("bridge", "D6240 (Pontic - Porcelain/Ceramic)");
        CDT_KEYWORD_MAP.put("denture", "D5110 (Complete Denture - Maxillary)");
        CDT_KEYWORD_MAP.put("veneer", "D2962 (Labial Veneer - Porcelain)");
        
        // Radiograph / imaging
        CDT_KEYWORD_MAP.put("x-ray", "D0220 (Periapical Radiograph)");
        CDT_KEYWORD_MAP.put("radiograph", "D0220 (Periapical Radiograph)");
        CDT_KEYWORD_MAP.put("bitewing", "D0272 (Bitewing Radiographs - Two Films)");
        CDT_KEYWORD_MAP.put("panoramic", "D0330 (Panoramic Radiograph)");
        
        // Whitening / cosmetic
        CDT_KEYWORD_MAP.put("whitening", "D9972 (External Bleaching)");
        CDT_KEYWORD_MAP.put("bleaching", "D9972 (External Bleaching)");
        CDT_KEYWORD_MAP.put("stained", "D1110 (Prophylaxis - Adult)");
        
        // TMJ / occlusion
        CDT_KEYWORD_MAP.put("tmj", "D7880 (Occlusal Orthotic Device)");
        CDT_KEYWORD_MAP.put("jaw pain", "D7880 (Occlusal Orthotic Device)");
        CDT_KEYWORD_MAP.put("bruxism", "D9944 (Occlusal Guard)");
        CDT_KEYWORD_MAP.put("grinding", "D9944 (Occlusal Guard)");
        CDT_KEYWORD_MAP.put("night guard", "D9944 (Occlusal Guard)");
        
        // Sealant
        CDT_KEYWORD_MAP.put("sealant", "D1351 (Sealant - Per Tooth)");
        
        // Emergency
        CDT_KEYWORD_MAP.put("swelling", "D7510 (Incision & Drainage of Abscess)");
        CDT_KEYWORD_MAP.put("trauma", "D7140 (Simple Extraction)");
        CDT_KEYWORD_MAP.put("fractured", "D2393 (Resin-Based Composite - Three Surfaces)");
        CDT_KEYWORD_MAP.put("broken tooth", "D2740 (Crown - Porcelain/Ceramic)");
        CDT_KEYWORD_MAP.put("chipped", "D2391 (Resin-Based Composite - One Surface)");
        
        log.info("Loaded {} default CDT keyword mappings", CDT_KEYWORD_MAP.size());
    }

    /**
     * Reads a dentist's raw clinical note text and returns CDT code suggestions.
     * This runs entirely locally, requiring zero API calls to LLMs, ensuring 100% HIPAA compliance.
     */
    public List<AiRecommendation> analyzeNoteText(String noteText) {
        String lowerNote = noteText.toLowerCase();
        List<AiRecommendation> recommendations = new ArrayList<>();
        
        // Track which CDT codes we've already recommended to avoid duplicates
        List<String> addedCdtCodes = new ArrayList<>();

        for (Map.Entry<String, String> entry : CDT_KEYWORD_MAP.entrySet()) {
            if (lowerNote.contains(entry.getKey()) && !addedCdtCodes.contains(entry.getValue())) {
                boolean isHighConfidence = countMatches(lowerNote, entry.getKey()) > 1;
                addedCdtCodes.add(entry.getValue());

                recommendations.add(AiRecommendation.builder()
                        .category("CLINICAL")
                        .title("Suggested Procedure: " + entry.getValue())
                        .description("Detected keyword '" + entry.getKey() + "' → recommended CDT code.")
                        .suggestedAction("ADD_TO_TREATMENT_PLAN")
                        .confidenceScore(isHighConfidence ? 0.95 : 0.75)
                        .payload(entry.getValue())
                        .build());
            }
        }

        if (recommendations.isEmpty()) {
            recommendations.add(AiRecommendation.builder()
                    .category("CLINICAL")
                    .title("No specific procedure detected")
                    .description("Try including clinical terms like: toothache, cavity, bleeding, extraction, root canal, cleaning, crown, x-ray, etc.")
                    .confidenceScore(0.5)
                    .build());
        }

        return recommendations;
    }

    private int countMatches(String text, String target) {
        return (text.length() - text.replace(target, "").length()) / target.length();
    }
}
