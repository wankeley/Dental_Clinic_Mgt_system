package com.dentaflow.service;

import com.dentaflow.audit.AuditLogService;
import com.dentaflow.domain.appointment.Appointment;
import com.dentaflow.domain.notification.Notification;
import com.dentaflow.domain.patient.Patient;
import com.dentaflow.domain.user.User;
import com.dentaflow.dto.AppointmentRequestDto;
import com.dentaflow.dto.AppointmentResponseDto;
import com.dentaflow.dto.PagedResponse;
import com.dentaflow.exception.BadRequestException;
import com.dentaflow.exception.ResourceNotFoundException;
import com.dentaflow.filter.GenericSpecification;
import com.dentaflow.repository.AppointmentRepository;
import com.dentaflow.repository.PatientRepository;
import com.dentaflow.repository.UserRepository;
import com.dentaflow.repository.ClinicalNoteRepository;
import com.dentaflow.repository.VisitSummaryRepository;
import com.dentaflow.repository.PatientCheckInRepository;
import com.dentaflow.repository.InvoiceRepository;
import com.dentaflow.domain.queue.PatientCheckIn;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class AppointmentService {

    private final AppointmentRepository appointmentRepository;
    private final PatientRepository patientRepository;
    private final UserRepository userRepository;
    private final AuditLogService auditLogService;
    private final NotificationService notificationService;

    private final SchedulingService schedulingService;
    private final ClinicalNoteRepository clinicalNoteRepository;

    private final VisitSummaryRepository visitSummaryRepository;
    private final PatientCheckInRepository patientCheckInRepository;
    private final InvoiceRepository invoiceRepository;
    private final SimpMessagingTemplate messagingTemplate;

    @Transactional
    public AppointmentResponseDto bookAppointment(AppointmentRequestDto request) {
        Patient patient = patientRepository.findById(request.getPatientId())
                .orElseThrow(() -> new ResourceNotFoundException("Patient", "id", request.getPatientId()));
        if (patient.isDeleted()) throw new BadRequestException("Patient is currently deleted");

        User dentist = userRepository.findById(request.getDentistId())
                .orElseThrow(() -> new ResourceNotFoundException("Dentist", "id", request.getDentistId()));

        if (!request.getStartTime().isBefore(request.getEndTime())) {
            throw new BadRequestException("End date can't be below or behind start date");
        }

        boolean isOutOfHours = isOutOfHours(request.getStartTime(), request.getEndTime());
        
        if (isOutOfHours && !request.isEmergency()) {
            throw new BadRequestException("Appointments outside 8:00 AM - 4:00 PM require the 'Out of Working Hours' flag to be enabled.");
        }
        
        if (request.isEmergency() && (request.getEmergencyReason() == null || request.getEmergencyReason().isBlank())) {
            throw new BadRequestException("A reason must be provided for out-of-hours appointments.");
        }

        // Availability check: verify dentist shift and time-off
        // Skip if it's an emergency/out-of-hours override
        if (!request.isEmergency()) {
            if (!schedulingService.isDentistAvailable(dentist.getId(), request.getStartTime(), request.getEndTime())) {
                throw new BadRequestException("Dentist is not available during the requested time. Check their schedule or use the 'Emergency' flag to override.");
            }
        }

        // Conflict check: Dentist double booking
        if (appointmentRepository.existsConflictingDentistAppointment(dentist.getId(), request.getStartTime(), request.getEndTime())) {
            throw new BadRequestException("Dentist is double-booked. Please select the next available slot.");
        }

        // Conflict check: Room overlap
        if (request.getTreatmentRoom() != null && !request.getTreatmentRoom().isBlank()) {
            if (appointmentRepository.existsConflictingRoomAppointment(request.getTreatmentRoom(), request.getStartTime(), request.getEndTime())) {
                throw new BadRequestException("Treatment Room is double-booked. Please assign another room.");
            }
        }

        // Check if the dentist is currently in treatment — if so, set new appointment to WAITING
        Appointment.Status initialStatus = Appointment.Status.SCHEDULED;
        LocalDateTime now = LocalDateTime.now();
        List<Appointment> dentistCurrentAppts = appointmentRepository.findByDentistIdAndStartTimeBetweenOrderByStartTimeAsc(
                dentist.getId(), now.minusHours(12), now.plusHours(12));
        boolean dentistInTreatment = dentistCurrentAppts.stream()
                .anyMatch(a -> a.getStatus() == Appointment.Status.IN_TREATMENT);
        if (dentistInTreatment) {
            initialStatus = Appointment.Status.WAITING;
            log.info("Dentist {} is currently in treatment — setting new appointment to WAITING", dentist.getId());
        }

        Appointment appointment = Appointment.builder()
                .patient(patient)
                .dentist(dentist)
                .startTime(request.getStartTime())
                .endTime(request.getEndTime())
                .reason(request.getReason())
                .priority(request.getPriority() != null ? request.getPriority() : Appointment.Priority.ROUTINE)
                .treatmentRoom(request.getTreatmentRoom())
                .notes(request.getNotes())
                .xRayOnly(request.isXRayOnly())
                .isEmergency(request.isEmergency())
                .emergencyReason(request.getEmergencyReason())
                .status(initialStatus)
                .build();
        if (initialStatus == Appointment.Status.WAITING) {
            appointment.setArrivalTime(now);
        }

        appointment = appointmentRepository.save(appointment);
        auditLogService.log("APPOINTMENT_BOOK", "Appointment", appointment.getId().toString(),
                "Booked " + appointment.getPriority() + " appointment for " + patient.getFullName());

        // Notify the assigned dentist
        try {
            String formattedTime = appointment.getStartTime()
                    .format(DateTimeFormatter.ofPattern("EEE, MMM d 'at' h:mm a"));
            notificationService.sendToUser(
                    dentist.getId(),
                    "New Appointment Booked",
                    "You have a new " + appointment.getPriority().name().toLowerCase()
                            + " appointment with " + patient.getFullName()
                            + " on " + formattedTime
                            + (appointment.getReason() != null ? " â€” " + appointment.getReason() : ""),
                    Notification.Type.APPOINTMENT_REMINDER,
                    "/appointments.html"
            );
        } catch (Exception e) {
            log.warn("Failed to send appointment notification to dentist {}: {}", dentist.getId(), e.getMessage());
        }

        return AppointmentResponseDto.fromEntity(appointment);
    }

    @Transactional(readOnly = true)
    public PagedResponse<AppointmentResponseDto> getAppointments(
            UUID patientId, UUID dentistId, String status, String priority, LocalDateTime from, LocalDateTime to, Pageable pageable) {

        Specification<Appointment> spec = Specification.where(null);

        if (patientId != null) {
            spec = spec.and(GenericSpecification.nestedEquals("patient", "id", patientId));
        }
        if (dentistId != null) {
            spec = spec.and(GenericSpecification.nestedEquals("dentist", "id", dentistId));
        }
        if (status != null) {
            spec = spec.and(GenericSpecification.equals("status", Appointment.Status.valueOf(status)));
        }
        if (priority != null) {
            spec = spec.and(GenericSpecification.equals("priority", Appointment.Priority.valueOf(priority)));
        }
        if (from != null || to != null) {
            spec = spec.and(GenericSpecification.between("startTime", from, to));
        }

        Page<Appointment> page = appointmentRepository.findAll(spec, pageable);
        List<AppointmentResponseDto> content = page.getContent().stream()
                .sorted(Comparator.comparing(Appointment::getStartTime,
                        Comparator.nullsLast(LocalDateTime::compareTo)))
                .map(AppointmentResponseDto::fromEntity)
                .collect(Collectors.toList());

        if (!content.isEmpty()) {
            List<UUID> appointmentIds = content.stream().map(AppointmentResponseDto::getId).collect(Collectors.toList());
            List<UUID> notesApptIds = clinicalNoteRepository.findAppointmentIdsWithNotes(appointmentIds);
            List<Object[]> checkedInInfo = patientCheckInRepository.findCheckedInTimes(appointmentIds);
            
            java.util.Map<UUID, LocalDateTime> arrivalMap = checkedInInfo.stream()
                .collect(Collectors.toMap(
                    info -> (UUID) info[0],
                    info -> (LocalDateTime) info[1],
                    (v1, v2) -> v1 // handle duplicates if any
                ));

            LocalDateTime now = LocalDateTime.now();
            content.forEach(dto -> {
                if (notesApptIds.contains(dto.getId())) {
                    dto.setHasClinicalNote(true);
                }
                if (arrivalMap.containsKey(dto.getId())) {
                    dto.setCheckedIn(true);
                    // If arrivalTime is missing in appointment table, use the one from queue table
                    if (dto.getArrivalTime() == null) {
                        dto.setArrivalTime(arrivalMap.get(dto.getId()));
                    }
                }
                
                // Calculate wait time if checked in but treatment hasn't started
                if (dto.isCheckedIn() && dto.getTreatmentStartTime() == null && dto.getArrivalTime() != null) {
                    LocalDateTime referenceTime = dto.getArrivalTime();
                    // If arrival time is before appointment start time (e.g., from previous day), use appointment start time as reference
                    if (dto.getStartTime() != null && referenceTime.isBefore(dto.getStartTime())) {
                        referenceTime = dto.getStartTime();
                    }
                    long minutes = java.time.Duration.between(referenceTime, now).toMinutes();
                    // Cap wait time at 24 hours (1440 minutes) to prevent incorrect large values
                    dto.setWaitTimeMinutes(Math.max(0, Math.min(minutes, 1440)));
                }
            });
        }

        return new PagedResponse<>(content, page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages(), page.isLast());
    }

    @Transactional
    public AppointmentResponseDto updateStatus(UUID id, Appointment.Status newStatus) {
        Appointment appointment = appointmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Appointment", "id", id));

        Appointment.Status oldStatus = appointment.getStatus();

        // Validate status transition
        if (!isValidStatusTransition(oldStatus, newStatus)) {
            throw new BadRequestException("Cannot transition from " + oldStatus + " to " + newStatus);
        }

        appointment.setStatus(newStatus);
        
        LocalDateTime now = LocalDateTime.now();
        if (newStatus == Appointment.Status.WAITING) {
            if (appointment.getArrivalTime() == null) appointment.setArrivalTime(now);
            // Sync check-in record: create if missing, update status to CHECKED_IN
            patientCheckInRepository.findByAppointmentId(id).ifPresentOrElse(checkIn -> {
                // If check-in exists but is in an earlier state, keep it as-is (CHECKED_IN is appropriate for WAITING)
                log.info("Patient check-in {} already exists for WAITING appointment {}", checkIn.getId(), id);
            }, () -> {
                // Create a new check-in record for walk-in / modal status change
                int nextPos = patientCheckInRepository.findMaxQueuePosition().orElse(0) + 1;
                PatientCheckIn newCheckIn = PatientCheckIn.builder()
                        .appointment(appointment)
                        .patient(appointment.getPatient())
                        .checkInTime(now)
                        .status(PatientCheckIn.Status.CHECKED_IN)
                        .queuePosition(nextPos)
                        .build();
                patientCheckInRepository.save(newCheckIn);
                log.info("Auto-created check-in for appointment {} when status changed to WAITING", id);
            });
        } else if (newStatus == Appointment.Status.IN_TREATMENT) {
            if (appointment.getTreatmentStartTime() == null) appointment.setTreatmentStartTime(now);
            // Sync check-in record: create if missing, and set to IN_PROGRESS so clinical notes can be saved
            patientCheckInRepository.findByAppointmentId(id).ifPresentOrElse(checkIn -> {
                if (checkIn.getStatus() != PatientCheckIn.Status.COMPLETED &&
                    checkIn.getStatus() != PatientCheckIn.Status.NO_SHOW) {
                    checkIn.setStatus(PatientCheckIn.Status.IN_PROGRESS);
                    if (checkIn.getCalledTime() == null) checkIn.setCalledTime(now);
                    if (checkIn.getSeenTime() == null) checkIn.setSeenTime(now);
                    patientCheckInRepository.save(checkIn);
                    log.info("Updated check-in {} to IN_PROGRESS for appointment {}", checkIn.getId(), id);
                }
            }, () -> {
                // Create a new check-in record and set directly to IN_PROGRESS
                int nextPos = patientCheckInRepository.findMaxQueuePosition().orElse(0) + 1;
                PatientCheckIn newCheckIn = PatientCheckIn.builder()
                        .appointment(appointment)
                        .patient(appointment.getPatient())
                        .checkInTime(now)
                        .calledTime(now)
                        .seenTime(now)
                        .status(PatientCheckIn.Status.IN_PROGRESS)
                        .queuePosition(nextPos)
                        .build();
                patientCheckInRepository.save(newCheckIn);
                log.info("Auto-created IN_PROGRESS check-in for appointment {} when status changed to IN_TREATMENT", id);
            });
        } else if (newStatus == Appointment.Status.COMPLETED) {
            if (appointment.getTreatmentEndTime() == null) appointment.setTreatmentEndTime(now);
            // Free remaining slot time
            if (now.isAfter(appointment.getStartTime()) && now.isBefore(appointment.getEndTime())) {
                appointment.setEndTime(now);
            }
            // Also complete the treatment check-in (queue entry) if there's one active
            patientCheckInRepository.findByAppointmentId(id).ifPresent(checkIn -> {
                if (checkIn.getStatus() != PatientCheckIn.Status.COMPLETED &&
                    checkIn.getStatus() != PatientCheckIn.Status.NO_SHOW) {
                    checkIn.setStatus(PatientCheckIn.Status.COMPLETED);
                    checkIn.setCompletedTime(now);
                    if (checkIn.getSeenTime() == null) checkIn.setSeenTime(now);
                    if (checkIn.getCalledTime() == null) checkIn.setCalledTime(now);
                    patientCheckInRepository.save(checkIn);
                    log.info("Auto-completed treatment check-in {} via appointment completion", checkIn.getId());
                    
                    // Send notification to receptionists
                    try {
                        notificationService.sendToReceptionists(
                                "Treatment Ended - Next Patient Ready",
                                appointment.getPatient().getFullName() + " has completed treatment. Next patient in queue can now be called.",
                                Notification.Type.QUEUE_UPDATE,
                                "/waiting-room.html"
                        );
                    } catch (Exception e) {
                        log.warn("Failed to send check-in completed notification to receptionists: {}", e.getMessage());
                    }
                }
            });
        } else if (newStatus == Appointment.Status.CANCELLED) {
            // Free remaining slot time
            if (now.isBefore(appointment.getStartTime())) {
                appointment.setEndTime(appointment.getStartTime());
            } else if (now.isBefore(appointment.getEndTime())) {
                appointment.setEndTime(now);
            }
        }
        
        Appointment savedAppointment = appointmentRepository.save(appointment);

        // Audit the specific state transition
        auditLogService.log("APPOINTMENT_TRANSITION", "Appointment", savedAppointment.getId().toString(),
                "Status changed from " + oldStatus + " to " + newStatus);



        // TODO: Fire Notification Hook (e.g. SMS reminder if newStatus == CONFIRMED)

        AppointmentResponseDto dto = AppointmentResponseDto.fromEntity(savedAppointment);
        try {
            messagingTemplate.convertAndSend("/topic/queue", dto);
        } catch (Exception e) {
            log.error("Failed to broadcast queue update: {}", e.getMessage());
        }

        return dto;
    }



    /**
     * Check if an appointment can be edited.
     * Returns a map with "editable" boolean and "reasons" list if not editable.
     */
    @Transactional(readOnly = true)
    public java.util.Map<String, Object> checkEditable(UUID appointmentId) {
        Appointment appointment = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Appointment", "id", appointmentId));

        java.util.Map<String, Object> result = new java.util.LinkedHashMap<>();
        List<String> reasons = new java.util.ArrayList<>();

        // Check status â€” only SCHEDULED or CONFIRMED can be edited
        if (appointment.getStatus() != Appointment.Status.SCHEDULED
                && appointment.getStatus() != Appointment.Status.CONFIRMED) {
            reasons.add("This appointment has already been " + appointment.getStatus().name().toLowerCase().replace("_", " ") + " and cannot be modified.");
        }

        // Check clinical notes
        if (clinicalNoteRepository.findByAppointmentId(appointmentId).isPresent()) {
            reasons.add("A clinical note has been recorded for this visit.");
        }



        // Check visit summaries
        if (visitSummaryRepository.findByAppointmentId(appointmentId).isPresent()) {
            reasons.add("A visit summary exists for this appointment.");
        }



        // Check patient check-in
        if (patientCheckInRepository.findByAppointmentId(appointmentId).isPresent()) {
            reasons.add("The patient has already been checked in for this appointment.");
        }

        result.put("editable", reasons.isEmpty());
        result.put("reasons", reasons);
        result.put("status", appointment.getStatus().name());
        return result;
    }

    /**
     * Update time tracking fields (arrival, treatment start, treatment end) manually.
     */
    @Transactional
    public AppointmentResponseDto updateTimeTracking(
            UUID id, LocalDateTime arrivalTime, LocalDateTime treatmentStartTime, LocalDateTime treatmentEndTime) {
        Appointment appointment = appointmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Appointment", "id", id));

        if (arrivalTime != null) appointment.setArrivalTime(arrivalTime);
        if (treatmentStartTime != null) appointment.setTreatmentStartTime(treatmentStartTime);
        if (treatmentEndTime != null) appointment.setTreatmentEndTime(treatmentEndTime);

        appointment = appointmentRepository.save(appointment);
        auditLogService.log("APPOINTMENT_TIMING", "Appointment", id.toString(), "Updated manual time tracking");
        
        return AppointmentResponseDto.fromEntity(appointment);
    }

    @Transactional
    public AppointmentResponseDto updateAppointment(UUID id, AppointmentRequestDto request) {
        Appointment appointment = appointmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Appointment", "id", id));

        // Verify editability
        java.util.Map<String, Object> editCheck = checkEditable(id);
        if (!(boolean) editCheck.get("editable")) {
            throw new BadRequestException("Appointment cannot be updated: " + editCheck.get("reasons"));
        }

        User dentist = userRepository.findById(request.getDentistId())
                .orElseThrow(() -> new ResourceNotFoundException("Dentist", "id", request.getDentistId()));

        if (!request.getStartTime().isBefore(request.getEndTime())) {
            throw new BadRequestException("End date can't be below or behind start date");
        }

        // Availability and conflict checks, if changed
        boolean timeChanged = !appointment.getStartTime().equals(request.getStartTime()) 
                || !appointment.getEndTime().equals(request.getEndTime());
        boolean dentistChanged = !appointment.getDentist().getId().equals(request.getDentistId());

        if ((timeChanged || dentistChanged) && !request.isEmergency()) {
            if (!schedulingService.isDentistAvailable(dentist.getId(), request.getStartTime(), request.getEndTime())) {
                throw new BadRequestException("Dentist is not available during the requested time.");
            }
        }

        // Dentist double booking check
        if (timeChanged || dentistChanged) {
            List<Appointment> conflicts = appointmentRepository.findByDentistIdAndStartTimeBetweenOrderByStartTimeAsc(
                    dentist.getId(), request.getStartTime().minusHours(24), request.getEndTime().plusHours(24));
            for (Appointment other : conflicts) {
                if (!other.getId().equals(id) 
                        && other.getStatus() != Appointment.Status.CANCELLED 
                        && other.getStatus() != Appointment.Status.NO_SHOW 
                        && other.getStatus() != Appointment.Status.COMPLETED) {
                    if (other.getStartTime().isBefore(request.getEndTime()) && other.getEndTime().isAfter(request.getStartTime())) {
                        throw new BadRequestException("Dentist is double-booked. Please select the next available slot.");
                    }
                }
            }
        }

        appointment.setDentist(dentist);
        appointment.setStartTime(request.getStartTime());
        appointment.setEndTime(request.getEndTime());
        appointment.setReason(request.getReason());
        appointment.setNotes(request.getNotes());
        appointment.setTreatmentRoom(request.getTreatmentRoom());
        appointment.setPriority(request.getPriority() != null ? request.getPriority() : Appointment.Priority.ROUTINE);
        appointment.setXRayOnly(request.isXRayOnly());
        appointment.setEmergency(request.isEmergency());
        appointment.setEmergencyReason(request.getEmergencyReason());

        appointment = appointmentRepository.save(appointment);
        auditLogService.log("APPOINTMENT_UPDATE", "Appointment", id.toString(), "Updated appointment details");

        return AppointmentResponseDto.fromEntity(appointment);
    }

    private boolean isValidStatusTransition(Appointment.Status oldStatus, Appointment.Status newStatus) {
        if (oldStatus == newStatus) return true;
        
        switch (oldStatus) {
            case SCHEDULED:
                return newStatus == Appointment.Status.CONFIRMED 
                        || newStatus == Appointment.Status.WAITING 
                        || newStatus == Appointment.Status.CANCELLED 
                        || newStatus == Appointment.Status.NO_SHOW;
            case CONFIRMED:
                return newStatus == Appointment.Status.WAITING 
                        || newStatus == Appointment.Status.CANCELLED 
                        || newStatus == Appointment.Status.NO_SHOW 
                        || newStatus == Appointment.Status.IN_TREATMENT;
            case WAITING:
                return newStatus == Appointment.Status.IN_TREATMENT 
                        || newStatus == Appointment.Status.CANCELLED 
                        || newStatus == Appointment.Status.NO_SHOW;
            case IN_TREATMENT:
                return newStatus == Appointment.Status.COMPLETED 
                        || newStatus == Appointment.Status.WAITING;
            case COMPLETED:
            case CANCELLED:
            case NO_SHOW:
            default:
                return false;
        }
    }

    /**
     * Reassign an appointment to a different dentist.
     * Only allowed if the appointment is not COMPLETED, CANCELLED, or NO_SHOW.
     */
    @Transactional
    public AppointmentResponseDto reassignAppointment(UUID appointmentId, UUID newDentistId) {
        Appointment appointment = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Appointment", "id", appointmentId));

        if (appointment.getStatus() == Appointment.Status.COMPLETED
                || appointment.getStatus() == Appointment.Status.CANCELLED
                || appointment.getStatus() == Appointment.Status.NO_SHOW) {
            throw new BadRequestException("Cannot reassign an appointment with status: " + appointment.getStatus());
        }

        User newDentist = userRepository.findById(newDentistId)
                .orElseThrow(() -> new ResourceNotFoundException("Dentist", "id", newDentistId));

        UUID oldDentistId = appointment.getDentist().getId();
        String oldDentistName = appointment.getDentist().getFullName();

        appointment.setDentist(newDentist);
        appointment = appointmentRepository.save(appointment);

        auditLogService.log("APPOINTMENT_REASSIGN", "Appointment", appointmentId.toString(),
                "Reassigned from " + oldDentistName + " to " + newDentist.getFullName());

        // Notify old dentist
        try {
            notificationService.sendToUser(
                    oldDentistId,
                    "Appointment Reassigned",
                    "Your appointment with " + appointment.getPatient().getFullName()
                            + " has been reassigned to Dr. " + newDentist.getLastName(),
                    Notification.Type.APPOINTMENT_REMINDER,
                    "/appointments.html"
            );
        } catch (Exception e) {
            log.warn("Failed to notify old dentist about reassignment: {}", e.getMessage());
        }

        // Notify new dentist
        try {
            String formattedTime = appointment.getStartTime()
                    .format(DateTimeFormatter.ofPattern("EEE, MMM d 'at' h:mm a"));
            notificationService.sendToUser(
                    newDentistId,
                    "New Appointment Assigned",
                    "You have been assigned an appointment with " + appointment.getPatient().getFullName()
                            + " on " + formattedTime,
                    Notification.Type.APPOINTMENT_REMINDER,
                    "/appointments.html"
            );
        } catch (Exception e) {
            log.warn("Failed to notify new dentist about reassignment: {}", e.getMessage());
        }

        return AppointmentResponseDto.fromEntity(appointment);
    }

    private boolean isOutOfHours(LocalDateTime start, LocalDateTime end) {
        LocalTime openingTime = LocalTime.of(8, 0);
        LocalTime closingTime = LocalTime.of(16, 0);
        
        LocalTime startLocal = start.toLocalTime();
        LocalTime endLocal = end.toLocalTime();
        
        return startLocal.isBefore(openingTime) || endLocal.isAfter(closingTime);
    }
}
