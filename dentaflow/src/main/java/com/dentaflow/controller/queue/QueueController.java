package com.dentaflow.controller.queue;

import com.dentaflow.dto.*;
import com.dentaflow.security.CustomUserDetails;
import com.dentaflow.service.QueueManagementService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/queue")
@RequiredArgsConstructor
public class QueueController {

    private final QueueManagementService queueService;

    @PostMapping("/check-in")
    @PreAuthorize("hasAuthority('QUEUE_EDIT') or hasRole('DENTIST') or hasRole('SUPER_ADMIN')")
    public ApiResponse<PatientCheckInDto> checkIn(@Valid @RequestBody CheckInRequest request) {
        UUID userId = getCurrentUserId();
        return ApiResponse.created("Patient checked in", queueService.checkInPatient(request, userId));
    }

    @PostMapping("/walk-in")
    @PreAuthorize("hasAuthority('QUEUE_EDIT') or hasRole('DENTIST') or hasRole('SUPER_ADMIN')")
    public ApiResponse<PatientCheckInDto> registerWalkIn(@Valid @RequestBody QuickWalkInRequest request) {
        UUID userId = getCurrentUserId();
        return ApiResponse.created("Patient registered and checked in", queueService.registerWalkIn(request, userId));
    }

    @GetMapping("/current")
    @PreAuthorize("hasAuthority('QUEUE_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<List<PatientCheckInDto>> getCurrentQueue() {
        return ApiResponse.success(queueService.getCurrentQueue());
    }

    @GetMapping("/stats")
    @PreAuthorize("hasAuthority('QUEUE_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<QueueStatusDto> getQueueStats() {
        return ApiResponse.success(queueService.getQueueStats());
    }

    @PutMapping("/{id}/call")
    @PreAuthorize("hasAuthority('QUEUE_EDIT') or hasRole('DENTIST') or hasRole('SUPER_ADMIN')")
    public ApiResponse<PatientCheckInDto> callPatient(@PathVariable UUID id) {
        return ApiResponse.success("Patient called", queueService.callSpecificPatient(id));
    }

    @PutMapping("/call-next")
    @PreAuthorize("hasAuthority('QUEUE_EDIT') or hasRole('DENTIST') or hasRole('SUPER_ADMIN')")
    public ApiResponse<PatientCheckInDto> callNextPatient() {
        return ApiResponse.success("Next patient called", queueService.callNextPatient());
    }

    @PutMapping("/{id}/start")
    @PreAuthorize("hasAuthority('QUEUE_EDIT') or hasRole('DENTIST') or hasRole('SUPER_ADMIN')")
    public ApiResponse<PatientCheckInDto> startVisit(@PathVariable UUID id) {
        return ApiResponse.success("Visit started", queueService.markInProgress(id));
    }

    @PutMapping("/{id}/complete")
    @PreAuthorize("hasAuthority('QUEUE_EDIT') or hasRole('DENTIST') or hasRole('SUPER_ADMIN')")
    public ApiResponse<PatientCheckInDto> completeVisit(@PathVariable UUID id) {
        return ApiResponse.success("Visit completed", queueService.completeVisit(id));
    }

    @PutMapping("/{id}/no-show")
    @PreAuthorize("hasAuthority('QUEUE_EDIT') or hasRole('DENTIST') or hasRole('SUPER_ADMIN')")
    public ApiResponse<PatientCheckInDto> markNoShow(@PathVariable UUID id) {
        return ApiResponse.success("Marked as no-show", queueService.markNoShow(id));
    }

    @GetMapping("/appointment/{appointmentId}")
    @PreAuthorize("hasAuthority('QUEUE_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<PatientCheckInDto> getCheckInForAppointment(@PathVariable UUID appointmentId) {
        PatientCheckInDto dto = queueService.getCheckInForAppointment(appointmentId);
        return ApiResponse.success(dto);
    }

    @GetMapping("/config")
    @PreAuthorize("hasAuthority('QUEUE_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<QueueConfigurationDto> getConfig() {
        return ApiResponse.success(queueService.getConfig());
    }

    @PutMapping("/config")
    @PreAuthorize("(hasAuthority('QUEUE_EDIT') and hasAnyRole('SUPER_ADMIN', 'CLINIC_ADMIN')) or hasRole('SUPER_ADMIN')")
    public ApiResponse<QueueConfigurationDto> updateConfig(@Valid @RequestBody QueueConfigurationDto config) {
        return ApiResponse.success("Queue configuration updated", queueService.updateConfig(config));
    }

    /**
     * Dentist-scoped queue: returns only the check-ins for the authenticated dentist's appointments.
     */
    @GetMapping("/my-queue")
    @PreAuthorize("hasRole('DENTIST') or hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN') or hasRole('RECEPTIONIST')")
    public ApiResponse<List<PatientCheckInDto>> getMyQueue() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean isDentist = auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_DENTIST"));
        boolean isAdminOrReceptionist = auth.getAuthorities().stream().anyMatch(a -> 
            a.getAuthority().equals("ROLE_SUPER_ADMIN") || 
            a.getAuthority().equals("ROLE_CLINIC_ADMIN") || 
            a.getAuthority().equals("ROLE_RECEPTIONIST"));

        // If admin or receptionist, show full queue. If only dentist, show their scoped queue.
        if (isAdminOrReceptionist && !isDentist) {
            return ApiResponse.success(queueService.getCurrentQueue());
        }

        UUID dentistId = getCurrentUserId();
        if (dentistId == null) {
            return ApiResponse.success(java.util.Collections.emptyList());
        }
        return ApiResponse.success(queueService.getDentistQueue(dentistId));
    }

    private UUID getCurrentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof CustomUserDetails) {
            return ((CustomUserDetails) auth.getPrincipal()).getId();
        }
        return null;
    }
}
