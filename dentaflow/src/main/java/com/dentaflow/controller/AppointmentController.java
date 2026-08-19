package com.dentaflow.controller;

import com.dentaflow.domain.appointment.Appointment;
import com.dentaflow.dto.ApiResponse;
import com.dentaflow.dto.AppointmentRequestDto;
import com.dentaflow.dto.AppointmentResponseDto;
import com.dentaflow.dto.PagedResponse;
import com.dentaflow.exception.BadRequestException;
import com.dentaflow.repository.AppointmentRepository;
import com.dentaflow.service.AppointmentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.*;
import com.dentaflow.repository.UserRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/appointments")
@RequiredArgsConstructor
public class AppointmentController {

    private final AppointmentService appointmentService;
    private final AppointmentRepository appointmentRepository;
    private final UserRepository userRepository;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<PagedResponse<AppointmentResponseDto>> getAppointments(
            @RequestParam(required = false) UUID patientId,
            @RequestParam(required = false) UUID dentistId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String priority,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {

        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "startTime"));
        return ApiResponse.success(appointmentService.getAppointments(patientId, dentistId, status, priority, from, to, pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<AppointmentResponseDto> getAppointmentById(@PathVariable UUID id) {
        return appointmentRepository.findByIdAndDeletedAtIsNull(id)
                .map(appt -> ApiResponse.success(AppointmentResponseDto.fromEntity(appt)))
                .orElseThrow(() -> new RuntimeException("Appointment not found"));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('APPOINTMENT_EDIT') or hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN') or hasRole('RECEPTIONIST')")
    public ApiResponse<AppointmentResponseDto> bookAppointment(@Valid @RequestBody AppointmentRequestDto request) {
        return ApiResponse.created("Appointment booked successfully", appointmentService.bookAppointment(request));
    }

    @PutMapping("/{id}/status")
    @PreAuthorize("hasAuthority('APPOINTMENT_EDIT') or hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN') or hasRole('RECEPTIONIST') or hasRole('DENTIST')")
    public ApiResponse<AppointmentResponseDto> updateStatus(
            @PathVariable UUID id,
            @RequestBody Map<String, String> payload) {

        if (payload == null || !payload.containsKey("status")) {
            throw new BadRequestException("Status parameter is required");
        }

        String statusStr = payload.get("status");
        if (statusStr == null || statusStr.trim().isEmpty()) {
            throw new BadRequestException("Status cannot be empty");
        }

        Appointment.Status status;
        try {
            status = Appointment.Status.valueOf(statusStr.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Invalid status value: " + statusStr);
        }

        return ApiResponse.success("Appointment status updated", appointmentService.updateStatus(id, status));
    }



    /**
     * Returns COMPLETED appointments that have no invoice yet.
     * Used by the receptionist "Ready to Bill" tab in the billing page.
     */
    @GetMapping("/ready-to-bill")
    @PreAuthorize("hasAuthority('BILLING_VIEW') or hasAuthority('APPOINTMENT_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<List<AppointmentResponseDto>> getReadyToBill() {
        List<AppointmentResponseDto> result = appointmentRepository.findCompletedWithoutInvoice()
                .stream()
                .map(AppointmentResponseDto::fromEntity)
                .collect(Collectors.toList());
        return ApiResponse.success(result);
    }

    /**
     * Check if an appointment can be edited (not linked to clinical notes, billing, etc.)
     */
    @GetMapping("/{id}/editable")
    @PreAuthorize("hasAuthority('APPOINTMENT_EDIT') or hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN') or hasRole('RECEPTIONIST')")
    public ApiResponse<java.util.Map<String, Object>> checkEditable(@PathVariable UUID id) {
        return ApiResponse.success(appointmentService.checkEditable(id));
    }

    /**
     * Update an appointment's details (time, dentist, room, reason, notes).
     * Only allowed if the appointment is not in use by any other service.
     */
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('APPOINTMENT_EDIT') or hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN') or hasRole('RECEPTIONIST')")
    public ApiResponse<AppointmentResponseDto> updateAppointment(
            @PathVariable UUID id,
            @Valid @RequestBody AppointmentRequestDto request) {
        return ApiResponse.success("Appointment updated successfully", appointmentService.updateAppointment(id, request));
    }

    /**
     * Returns today's appointments for the currently authenticated dentist.
     * Dentists use this to see their own schedule.
     */
    @PutMapping("/{id}/times")
    @PreAuthorize("hasAuthority('APPOINTMENT_EDIT') or hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN') or hasRole('RECEPTIONIST') or hasRole('DENTIST')")
    public ApiResponse<AppointmentResponseDto> updateTimeTracking(
            @PathVariable UUID id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime arrivalTime,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime treatmentStartTime,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime treatmentEndTime) {
        return ApiResponse.success("Time tracking updated", appointmentService.updateTimeTracking(id, arrivalTime, treatmentStartTime, treatmentEndTime));
    }

    /**
     * Reassign an appointment to a different dentist.
     * Only allowed if appointment is not COMPLETED, CANCELLED, or NO_SHOW.
     */
    @PutMapping("/{id}/reassign")
    @PreAuthorize("hasAuthority('APPOINTMENT_EDIT') or hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN') or hasRole('RECEPTIONIST')")
    public ApiResponse<AppointmentResponseDto> reassignAppointment(
            @PathVariable UUID id,
            @RequestBody Map<String, String> payload) {

        if (payload == null || !payload.containsKey("dentistId")) {
            throw new BadRequestException("dentistId is required");
        }

        UUID newDentistId;
        try {
            newDentistId = UUID.fromString(payload.get("dentistId"));
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Invalid dentistId format");
        }

        return ApiResponse.success("Appointment reassigned successfully",
                appointmentService.reassignAppointment(id, newDentistId));
    }

    @GetMapping("/my-today")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<AppointmentResponseDto>> getMyTodayAppointments() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String username = auth.getName();

        return userRepository.findByUsernameAndDeletedAtIsNull(username)
                .map(user -> {
                    LocalDateTime startOfDay = LocalDateTime.now().withHour(0).withMinute(0).withSecond(0);
                    LocalDateTime endOfDay = LocalDateTime.now().withHour(23).withMinute(59).withSecond(59);
                    List<AppointmentResponseDto> appts = appointmentRepository
                            .findByDentistIdAndStartTimeBetweenOrderByStartTimeAsc(user.getId(), startOfDay, endOfDay)
                            .stream()
                            .map(AppointmentResponseDto::fromEntity)
                            .collect(Collectors.toList());
                    return ApiResponse.success(appts);
                })
                .orElse(ApiResponse.success(List.of()));
    }
}
