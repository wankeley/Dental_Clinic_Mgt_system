package com.dentaflow.controller;

import com.dentaflow.dto.ApiResponse;
import com.dentaflow.service.RecallService;
import com.dentaflow.service.RecallService.RecallDto;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/recalls")
@RequiredArgsConstructor
public class RecallController {

    private final RecallService recallService;

    @GetMapping
    @PreAuthorize("hasAuthority('PATIENT_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<List<RecallDto>> getDue(@RequestParam(defaultValue = "6") int months,
                                               @RequestParam(required = false) String search) {
        return ApiResponse.success(recallService.getDueRecalls(months, search));
    }

    @GetMapping("/count")
    @PreAuthorize("hasAuthority('PATIENT_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<Map<String, Long>> count(@RequestParam(defaultValue = "6") int months) {
        return ApiResponse.success(Map.of("due", recallService.countDue(months)));
    }

    @PostMapping("/{patientId}/reminded")
    @PreAuthorize("hasAuthority('PATIENT_EDIT') or hasAuthority('APPOINTMENT_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<Void> markReminded(@PathVariable UUID patientId) {
        recallService.markReminded(patientId);
        return ApiResponse.success("Reminder recorded", null);
    }
}
