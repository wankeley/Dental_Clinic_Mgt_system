package com.dentaflow.controller.scheduling;

import com.dentaflow.domain.scheduling.TimeOff;
import com.dentaflow.dto.*;
import com.dentaflow.security.CustomUserDetails;
import com.dentaflow.service.SchedulingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/scheduling")
@RequiredArgsConstructor
public class SchedulingController {

    private final SchedulingService schedulingService;

    // ── Availability ──

    @GetMapping("/availability")
    @PreAuthorize("hasAuthority('SCHEDULE_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<List<DentistAvailabilityDto>> getAllAvailability() {
        return ApiResponse.success(schedulingService.getAllAvailability());
    }

    @GetMapping("/availability/{dentistId}")
    @PreAuthorize("hasAuthority('SCHEDULE_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<List<DentistAvailabilityDto>> getAvailability(@PathVariable UUID dentistId) {
        return ApiResponse.success(schedulingService.getAvailability(dentistId));
    }

    @PostMapping("/availability")
    @PreAuthorize("hasAuthority('SCHEDULE_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<DentistAvailabilityDto> createAvailability(@Valid @RequestBody CreateAvailabilityRequest request) {
        return ApiResponse.created("Availability slot created", schedulingService.createAvailability(request));
    }

    @PutMapping("/availability/{id}")
    @PreAuthorize("hasAuthority('SCHEDULE_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<DentistAvailabilityDto> updateAvailability(@PathVariable UUID id,
                                                                   @Valid @RequestBody CreateAvailabilityRequest request) {
        return ApiResponse.success("Availability slot updated", schedulingService.updateAvailability(id, request));
    }

    @DeleteMapping("/availability/{id}")
    @PreAuthorize("hasAuthority('SCHEDULE_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<Void> deleteAvailability(@PathVariable UUID id) {
        schedulingService.deleteAvailability(id);
        return ApiResponse.success("Availability slot deleted", null);
    }

    @PostMapping("/availability/{id}/approve")
    @PreAuthorize("hasAuthority('SCHEDULE_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<DentistAvailabilityDto> approveAvailability(@PathVariable UUID id) {
        return ApiResponse.success("Availability approved", schedulingService.approveAvailability(id));
    }

    @PostMapping("/availability/{id}/reject")
    @PreAuthorize("hasAuthority('SCHEDULE_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<DentistAvailabilityDto> rejectAvailability(@PathVariable UUID id) {
        return ApiResponse.success("Availability rejected", schedulingService.rejectAvailability(id));
    }

    // ── Shifts ──

    @GetMapping("/shifts")
    @PreAuthorize("hasAuthority('SCHEDULE_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<List<ShiftDto>> getShifts(
            @RequestParam(required = false) UUID userId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.success(schedulingService.getShifts(userId, from, to));
    }

    @PostMapping("/shifts")
    @PreAuthorize("hasAuthority('SCHEDULE_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<ShiftDto> createShift(@Valid @RequestBody CreateShiftRequest request) {
        return ApiResponse.created("Shift created", schedulingService.createShift(request));
    }

    @PostMapping("/shifts/generate")
    @PreAuthorize("hasAuthority('SCHEDULE_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<List<ShiftDto>> generateShifts(
            @RequestParam UUID userId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(defaultValue = "1") int weeks) {
        return ApiResponse.created("Shifts generated from availability",
                schedulingService.generateShiftsForPeriod(userId, startDate, weeks));
    }

    // ── Time-Off ──

    @GetMapping("/timeoff")
    @PreAuthorize("hasAuthority('SCHEDULE_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<List<TimeOffDto>> getTimeOff(
            @RequestParam(required = false) UUID userId,
            @RequestParam(required = false) TimeOff.Status status) {
        return ApiResponse.success(schedulingService.getTimeOff(userId, status));
    }

    @PostMapping("/timeoff")
    @PreAuthorize("hasAuthority('SCHEDULE_EDIT') or hasRole('SUPER_ADMIN') or (hasAuthority('SCHEDULE_VIEW') and @schedulingController.isRequestingOwnTimeOff(#request.userId))")
    public ApiResponse<TimeOffDto> requestTimeOff(@Valid @RequestBody CreateTimeOffRequest request) {
        return ApiResponse.created("Time-off request submitted", schedulingService.requestTimeOff(request));
    }

    @PutMapping("/timeoff/{id}/approve")
    @PreAuthorize("(hasAuthority('SCHEDULE_EDIT') and hasAnyRole('SUPER_ADMIN', 'CLINIC_ADMIN')) or hasRole('SUPER_ADMIN')")
    public ApiResponse<TimeOffDto> approveTimeOff(@PathVariable UUID id) {
        UUID approverId = getCurrentUserId();
        return ApiResponse.success("Time-off approved", schedulingService.approveTimeOff(id, approverId));
    }

    @PutMapping("/timeoff/{id}/reject")
    @PreAuthorize("(hasAuthority('SCHEDULE_EDIT') and hasAnyRole('SUPER_ADMIN', 'CLINIC_ADMIN')) or hasRole('SUPER_ADMIN')")
    public ApiResponse<TimeOffDto> rejectTimeOff(@PathVariable UUID id) {
        UUID approverId = getCurrentUserId();
        return ApiResponse.success("Time-off rejected", schedulingService.rejectTimeOff(id, approverId));
    }

    // ── Conflict Detection ──

    @GetMapping("/conflicts")
    @PreAuthorize("hasAuthority('SCHEDULE_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<Map<String, Object>> getConflicts(
            @RequestParam UUID dentistId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {
        return ApiResponse.success(schedulingService.getConflicts(dentistId, start, end));
    }

    private UUID getCurrentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof CustomUserDetails) {
            return ((CustomUserDetails) auth.getPrincipal()).getId();
        }
        throw new SecurityException("Unable to determine current user");
    }

    public boolean isRequestingOwnTimeOff(UUID requestedUserId) {
        try {
            UUID currentUserId = getCurrentUserId();
            return currentUserId.equals(requestedUserId);
        } catch (Exception e) {
            return false;
        }
    }
}
