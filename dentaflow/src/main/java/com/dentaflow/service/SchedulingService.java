package com.dentaflow.service;

import com.dentaflow.audit.AuditLogService;
import com.dentaflow.domain.scheduling.ApprovalStatus;
import com.dentaflow.domain.scheduling.DentistAvailability;
import com.dentaflow.domain.scheduling.Shift;
import com.dentaflow.domain.scheduling.TimeOff;
import com.dentaflow.domain.user.User;
import com.dentaflow.dto.*;
import com.dentaflow.exception.BadRequestException;
import com.dentaflow.exception.ResourceNotFoundException;
import com.dentaflow.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class SchedulingService {

    private final DentistAvailabilityRepository availabilityRepository;
    private final ShiftRepository shiftRepository;
    private final TimeOffRepository timeOffRepository;
    private final UserRepository userRepository;
    private final AppointmentRepository appointmentRepository;
    private final AuditLogService auditLogService;

    // ── Availability CRUD ──

    @Transactional
    public DentistAvailabilityDto createAvailability(CreateAvailabilityRequest request) {
        User user = userRepository.findById(request.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", request.getUserId()));

        if (!request.getStartTime().isBefore(request.getEndTime())) {
            throw new BadRequestException("Start time must be before end time");
        }

        if (availabilityRepository.existsOverlapping(user.getId(), request.getDayOfWeek(),
                request.getStartTime(), request.getEndTime())) {
            throw new BadRequestException("Overlapping availability slot already exists for this day");
        }

        // Set as PENDING for dentists, APPROVED for admins
        boolean isAdmin = user.getRoles().stream()
                .anyMatch(r -> r.getName().equals("SUPER_ADMIN") || r.getName().equals("CLINIC_ADMIN"));
        
        DentistAvailability availability = DentistAvailability.builder()
                .user(user)
                .dayOfWeek(request.getDayOfWeek())
                .startTime(request.getStartTime())
                .endTime(request.getEndTime())
                .isActive(true)
                .approvalStatus(isAdmin ? ApprovalStatus.APPROVED : ApprovalStatus.PENDING)
                .build();

        availability = availabilityRepository.save(availability);
        auditLogService.log("AVAILABILITY_CREATE", "DentistAvailability", availability.getId().toString(),
                "Created availability for " + user.getFullName() + " on " + request.getDayOfWeek());

        return DentistAvailabilityDto.fromEntity(availability);
    }

    @Transactional(readOnly = true)
    public List<DentistAvailabilityDto> getAvailability(UUID userId) {
        return availabilityRepository.findByUserIdAndDeletedAtIsNull(userId).stream()
                .map(DentistAvailabilityDto::fromEntity)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<DentistAvailabilityDto> getAllAvailability() {
        return availabilityRepository.findAllByDeletedAtIsNull().stream()
                .map(DentistAvailabilityDto::fromEntity)
                .collect(Collectors.toList());
    }

    @Transactional
    public DentistAvailabilityDto updateAvailability(UUID id, CreateAvailabilityRequest request) {
        DentistAvailability availability = availabilityRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Availability", "id", id));

        if (!request.getStartTime().isBefore(request.getEndTime())) {
            throw new BadRequestException("Start time must be before end time");
        }

        availability.setDayOfWeek(request.getDayOfWeek());
        availability.setStartTime(request.getStartTime());
        availability.setEndTime(request.getEndTime());
        availability = availabilityRepository.save(availability);

        auditLogService.log("AVAILABILITY_UPDATE", "DentistAvailability", id.toString(),
                "Updated availability slot");

        return DentistAvailabilityDto.fromEntity(availability);
    }

    @Transactional
    public void deleteAvailability(UUID id) {
        DentistAvailability availability = availabilityRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Availability", "id", id));
        availabilityRepository.delete(availability);
        auditLogService.log("AVAILABILITY_DELETE", "DentistAvailability", id.toString(),
                "Deleted availability slot");
    }

    @Transactional
    public DentistAvailabilityDto approveAvailability(UUID id) {
        DentistAvailability availability = availabilityRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Availability", "id", id));
        
        availability.setApprovalStatus(ApprovalStatus.APPROVED);
        availability = availabilityRepository.save(availability);
        
        auditLogService.log("AVAILABILITY_APPROVE", "DentistAvailability", id.toString(),
                "Approved availability for " + availability.getUser().getFullName());
        
        return DentistAvailabilityDto.fromEntity(availability);
    }

    @Transactional
    public DentistAvailabilityDto rejectAvailability(UUID id) {
        DentistAvailability availability = availabilityRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Availability", "id", id));
        
        availability.setApprovalStatus(ApprovalStatus.REJECTED);
        availability = availabilityRepository.save(availability);
        
        auditLogService.log("AVAILABILITY_REJECT", "DentistAvailability", id.toString(),
                "Rejected availability for " + availability.getUser().getFullName());
        
        return DentistAvailabilityDto.fromEntity(availability);
    }

    // ── Shift Management ──

    @Transactional
    public ShiftDto createShift(CreateShiftRequest request) {
        User user = userRepository.findById(request.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", request.getUserId()));

        if (!request.getStartTime().isBefore(request.getEndTime())) {
            throw new BadRequestException("Shift start time must be before end time");
        }
        
        // Phase 5 bounds validation
        if (!request.isEmergency()) {
            if (request.getStartTime().isBefore(LocalTime.of(7, 0)) || request.getEndTime().isAfter(LocalTime.of(18, 0))) {
                throw new BadRequestException("Standard shifts must be between 7:00 AM and 6:00 PM. Check 'Emergency Insertion' to override.");
            }
        }

        if (request.getBreakStartTime() != null && request.getBreakEndTime() != null) {
            if (!request.getBreakStartTime().isBefore(request.getBreakEndTime())) {
                throw new BadRequestException("Break start time must be before break end time");
            }
            if (request.getBreakStartTime().isBefore(request.getStartTime()) ||
                request.getBreakEndTime().isAfter(request.getEndTime())) {
                throw new BadRequestException("Break times must fall within shift times");
            }
        }

        // Check for approved time-off on this date
        if (timeOffRepository.existsApprovedOverlapping(user.getId(), request.getShiftDate(), request.getShiftDate())) {
            throw new BadRequestException("Cannot create shift: dentist has approved time-off on " + request.getShiftDate());
        }

        Shift shift = Shift.builder()
                .user(user)
                .shiftDate(request.getShiftDate())
                .startTime(request.getStartTime())
                .endTime(request.getEndTime())
                .breakStartTime(request.getBreakStartTime())
                .breakEndTime(request.getBreakEndTime())
                .notes(request.getNotes())
                .status(Shift.Status.SCHEDULED)
                .build();

        shift = shiftRepository.save(shift);
        auditLogService.log("SHIFT_CREATE", "Shift", shift.getId().toString(),
                "Created shift for " + user.getFullName() + " on " + request.getShiftDate());

        return ShiftDto.fromEntity(shift);
    }

    @Transactional(readOnly = true)
    public List<ShiftDto> getShifts(UUID userId, LocalDate from, LocalDate to) {
        if (userId != null) {
            return shiftRepository.findByUserIdAndShiftDateBetweenOrderByShiftDateAsc(userId, from, to).stream()
                    .map(ShiftDto::fromEntity)
                    .collect(Collectors.toList());
        }
        // Return all shifts for date range
        List<ShiftDto> allShifts = new ArrayList<>();
        for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
            shiftRepository.findByShiftDateOrderByStartTimeAsc(date).stream()
                    .map(ShiftDto::fromEntity)
                    .forEach(allShifts::add);
        }
        return allShifts;
    }

    @Transactional
    public List<ShiftDto> generateShiftsForWeek(UUID userId, LocalDate weekStart) {
        return generateShiftsForPeriod(userId, weekStart, 1);
    }

    @Transactional
    public List<ShiftDto> generateShiftsForPeriod(UUID userId, LocalDate startDate, int weeks) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));

        List<DentistAvailability> availability = availabilityRepository.findByUserIdAndIsActiveTrueAndApprovalStatus(userId, ApprovalStatus.APPROVED);
        if (availability.isEmpty()) {
            throw new BadRequestException("No approved availability configured for this dentist. Set up weekly availability and get it approved first.");
        }

        List<ShiftDto> generatedShifts = new ArrayList<>();
        int totalDays = weeks * 7;
        
        for (int i = 0; i < totalDays; i++) {
            LocalDate date = startDate.plusDays(i);
            DayOfWeek dow = date.getDayOfWeek();

            // Skip if dentist has time-off
            if (timeOffRepository.existsApprovedOverlapping(userId, date, date)) {
                continue;
            }

            // Skip if shift already exists for this date
            List<Shift> existingShifts = shiftRepository.findActiveShiftsForDate(userId, date);
            if (!existingShifts.isEmpty()) {
                continue;
            }

            // Generate shift from availability
            List<DentistAvailability> daySlots = availability.stream()
                    .filter(a -> a.getDayOfWeek() == dow)
                    .collect(Collectors.toList());

            for (DentistAvailability slot : daySlots) {
                Shift shift = Shift.builder()
                        .user(user)
                        .shiftDate(date)
                        .startTime(slot.getStartTime())
                        .endTime(slot.getEndTime())
                        .status(Shift.Status.SCHEDULED)
                        .build();
                shift = shiftRepository.save(shift);
                generatedShifts.add(ShiftDto.fromEntity(shift));
            }
        }

        auditLogService.log("SHIFT_GENERATE", "Shift", userId.toString(),
                "Generated " + generatedShifts.size() + " shifts for " + weeks + " week(s) starting " + startDate);

        return generatedShifts;
    }

    // ── Time-Off Management ──

    @Transactional
    public TimeOffDto requestTimeOff(CreateTimeOffRequest request) {
        User user = userRepository.findById(request.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", request.getUserId()));

        if (request.getStartDate().isAfter(request.getEndDate())) {
            throw new BadRequestException("Start date must be on or before end date");
        }

        if (timeOffRepository.existsApprovedOverlapping(user.getId(), request.getStartDate(), request.getEndDate())) {
            throw new BadRequestException("Overlapping approved time-off already exists for this period");
        }

        TimeOff timeOff = TimeOff.builder()
                .user(user)
                .startDate(request.getStartDate())
                .endDate(request.getEndDate())
                .reason(request.getReason())
                .notes(request.getNotes())
                .status(TimeOff.Status.PENDING)
                .build();

        timeOff = timeOffRepository.save(timeOff);
        auditLogService.log("TIMEOFF_REQUEST", "TimeOff", timeOff.getId().toString(),
                user.getFullName() + " requested " + request.getReason() + " from " + request.getStartDate() + " to " + request.getEndDate());

        return TimeOffDto.fromEntity(timeOff);
    }

    @Transactional
    public TimeOffDto approveTimeOff(UUID timeOffId, UUID approverUserId) {
        TimeOff timeOff = timeOffRepository.findById(timeOffId)
                .orElseThrow(() -> new ResourceNotFoundException("TimeOff", "id", timeOffId));

        if (timeOff.getStatus() != TimeOff.Status.PENDING) {
            throw new BadRequestException("Only pending time-off requests can be approved");
        }

        User approver = userRepository.findById(approverUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", approverUserId));

        timeOff.setStatus(TimeOff.Status.APPROVED);
        timeOff.setApprovedBy(approver);
        timeOff = timeOffRepository.save(timeOff);

        auditLogService.log("TIMEOFF_APPROVE", "TimeOff", timeOffId.toString(),
                "Approved by " + approver.getFullName());

        return TimeOffDto.fromEntity(timeOff);
    }

    @Transactional
    public TimeOffDto rejectTimeOff(UUID timeOffId, UUID approverUserId) {
        TimeOff timeOff = timeOffRepository.findById(timeOffId)
                .orElseThrow(() -> new ResourceNotFoundException("TimeOff", "id", timeOffId));

        if (timeOff.getStatus() != TimeOff.Status.PENDING) {
            throw new BadRequestException("Only pending time-off requests can be rejected");
        }

        User approver = userRepository.findById(approverUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", approverUserId));

        timeOff.setStatus(TimeOff.Status.REJECTED);
        timeOff.setApprovedBy(approver);
        timeOff = timeOffRepository.save(timeOff);

        auditLogService.log("TIMEOFF_REJECT", "TimeOff", timeOffId.toString(),
                "Rejected by " + approver.getFullName());

        return TimeOffDto.fromEntity(timeOff);
    }

    @Transactional(readOnly = true)
    public List<TimeOffDto> getTimeOff(UUID userId, TimeOff.Status status) {
        if (userId != null && status != null) {
            return timeOffRepository.findByUserIdAndStatusOrderByStartDateDesc(userId, status).stream()
                    .map(TimeOffDto::fromEntity).collect(Collectors.toList());
        }
        if (userId != null) {
            return timeOffRepository.findByUserIdAndDeletedAtIsNullOrderByStartDateDesc(userId).stream()
                    .map(TimeOffDto::fromEntity).collect(Collectors.toList());
        }
        if (status != null) {
            return timeOffRepository.findByStatusOrderByStartDateAsc(status).stream()
                    .map(TimeOffDto::fromEntity).collect(Collectors.toList());
        }
        return timeOffRepository.findAll().stream()
                .map(TimeOffDto::fromEntity).collect(Collectors.toList());
    }

    // ── Availability Checks (used by AppointmentService) ──

    /**
     * Check if a dentist is available during the given time range.
     * Returns true since staff scheduling constraints have been removed.
     */
    public boolean isDentistAvailable(UUID dentistId, LocalDateTime start, LocalDateTime end) {
        return true;
    }

    /**
     * Detect schedule conflicts for a dentist in a given time range.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getConflicts(UUID dentistId, LocalDateTime start, LocalDateTime end) {
        Map<String, Object> conflicts = new LinkedHashMap<>();
        
        conflicts.put("timeOffConflict", false);
        conflicts.put("outsideShiftConflict", false);

        boolean doubleBooked = appointmentRepository.existsConflictingDentistAppointment(dentistId, start, end);
        conflicts.put("doubleBookingConflict", doubleBooked);
        
        conflicts.put("hasConflict", doubleBooked);
        
        return conflicts;
    }
}