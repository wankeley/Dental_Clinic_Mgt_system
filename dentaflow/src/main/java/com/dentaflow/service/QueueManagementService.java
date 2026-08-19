package com.dentaflow.service;

import com.dentaflow.audit.AuditLogService;
import com.dentaflow.domain.appointment.Appointment;
import com.dentaflow.domain.notification.Notification;
import com.dentaflow.domain.patient.Patient;
import com.dentaflow.domain.queue.PatientCheckIn;
import com.dentaflow.domain.queue.QueueConfiguration;
import com.dentaflow.domain.user.User;
import com.dentaflow.dto.*;
import com.dentaflow.exception.BadRequestException;
import com.dentaflow.exception.ResourceNotFoundException;
import com.dentaflow.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class QueueManagementService {

    private final PatientCheckInRepository checkInRepository;
    private final PatientRepository patientRepository;
    private final QueueConfigurationRepository configRepository;
    private final AppointmentRepository appointmentRepository;
    private final UserRepository userRepository;
    private final AuditLogService auditLogService;
    private final NotificationService notificationService;
    private final SimpMessagingTemplate messagingTemplate;
    private final PatientService patientService;
    private final AppointmentService appointmentService;

    @Transactional
    public PatientCheckInDto checkInPatient(CheckInRequest request, UUID checkedInByUserId) {
        Appointment appointment = appointmentRepository.findById(request.getAppointmentId())
                .orElseThrow(() -> new ResourceNotFoundException("Appointment", "id", request.getAppointmentId()));

        // Validate appointment is for today
        LocalDate today = LocalDate.now();
        if (!appointment.getStartTime().toLocalDate().equals(today)) {
            throw new BadRequestException("Can only check in for today's appointments. This appointment is on " +
                    appointment.getStartTime().toLocalDate());
        }

        // Validate appointment status
        if (appointment.getStatus() != Appointment.Status.SCHEDULED &&
            appointment.getStatus() != Appointment.Status.CONFIRMED) {
            throw new BadRequestException("Cannot check in for appointment with status: " + appointment.getStatus());
        }

        // Check if already checked in
        Optional<PatientCheckIn> existing = checkInRepository.findByAppointmentIdAndStatusNot(
                request.getAppointmentId(), PatientCheckIn.Status.NO_SHOW);
        if (existing.isPresent() && existing.get().getStatus() != PatientCheckIn.Status.COMPLETED) {
            throw new BadRequestException("Patient is already checked in for this appointment");
        }

        // Check queue capacity
        QueueConfiguration config = getOrCreateConfig();
        long activeInQueue = checkInRepository.countByStatus(PatientCheckIn.Status.CHECKED_IN) +
                             checkInRepository.countByStatus(PatientCheckIn.Status.CALLED);
        if (activeInQueue >= config.getMaxQueueSize()) {
            throw new BadRequestException("Queue is at maximum capacity (" + config.getMaxQueueSize() + ")");
        }

        // Calculate queue position (only considering today's entrants)
        List<PatientCheckIn> activeQueue = checkInRepository.findActiveQueue(today.atStartOfDay(), today.plusDays(1).atStartOfDay());
        int nextPosition = activeQueue.isEmpty() ? 1 : activeQueue.get(activeQueue.size() - 1).getQueuePosition() + 1;

        User checkedInBy = null;
        if (checkedInByUserId != null) {
            checkedInBy = userRepository.findById(checkedInByUserId).orElse(null);
        }

        PatientCheckIn checkIn = PatientCheckIn.builder()
                .appointment(appointment)
                .patient(appointment.getPatient())
                .checkInTime(LocalDateTime.now())
                .status(PatientCheckIn.Status.CHECKED_IN)
                .queuePosition(nextPosition)
                .notes(request.getNotes())
                .checkedInBy(checkedInBy)
                .build();

        checkIn = checkInRepository.save(checkIn);

        // Auto-update appointment status to WAITING and set arrival time
        appointment.setStatus(Appointment.Status.WAITING);
        appointment.setArrivalTime(LocalDateTime.now());
        appointmentRepository.save(appointment);

        auditLogService.log("QUEUE_CHECK_IN", "PatientCheckIn", checkIn.getId().toString(),
                "Patient " + appointment.getPatient().getFullName() + " checked in, queue position: " + nextPosition);

        // Notify the dentist
        try {
            notificationService.sendToUser(
                    appointment.getDentist().getId(),
                    "Patient Checked In",
                    appointment.getPatient().getFullName() + " has checked in and is waiting (position #" + nextPosition + ")",
                    Notification.Type.QUEUE_UPDATE,
                    "/waiting-room.html"
            );
        } catch (Exception e) {
            log.warn("Failed to send check-in notification to dentist: {}", e.getMessage());
        }

        // Notify dental assistants
        try {
            notificationService.sendToDentalAssistants(
                    "Patient Checked In",
                    appointment.getPatient().getFullName() + " has checked in"
                            + (appointment.isXRayOnly() ? " (X-RAY ONLY)" : "")
                            + " â€” Queue #" + nextPosition,
                    Notification.Type.QUEUE_UPDATE,
                    "/waiting-room.html"
            );
        } catch (Exception e) {
            log.warn("Failed to send check-in notification to dental assistants: {}", e.getMessage());
        }

        messagingTemplate.convertAndSend("/topic/queue", "UPDATE");

        return PatientCheckInDto.fromEntity(checkIn);
    }

    @Transactional
    public PatientCheckInDto callNextPatient() {
        List<PatientCheckIn> waiting = checkInRepository.findByStatusInOrderByCheckInTimeAsc(
                List.of(PatientCheckIn.Status.CHECKED_IN));

        if (waiting.isEmpty()) {
            throw new BadRequestException("No patients waiting in the queue");
        }

        PatientCheckIn next = waiting.get(0);
        next.setStatus(PatientCheckIn.Status.CALLED);
        next.setCalledTime(LocalDateTime.now());
        next = checkInRepository.save(next);

        auditLogService.log("QUEUE_CALL", "PatientCheckIn", next.getId().toString(),
                "Called patient " + next.getPatient().getFullName());

        messagingTemplate.convertAndSend("/topic/queue", "UPDATE");

        return PatientCheckInDto.fromEntity(next);
    }

    @Transactional
    public PatientCheckInDto callSpecificPatient(UUID checkInId) {
        PatientCheckIn checkIn = checkInRepository.findById(checkInId)
                .orElseThrow(() -> new ResourceNotFoundException("CheckIn", "id", checkInId));

        if (checkIn.getStatus() != PatientCheckIn.Status.CHECKED_IN) {
            throw new BadRequestException("Patient must be in CHECKED_IN status to be called. Current: " + checkIn.getStatus());
        }

        checkIn.setStatus(PatientCheckIn.Status.CALLED);
        checkIn.setCalledTime(LocalDateTime.now());
        checkIn = checkInRepository.save(checkIn);

        auditLogService.log("QUEUE_CALL", "PatientCheckIn", checkIn.getId().toString(),
                "Called patient " + checkIn.getPatient().getFullName());

        messagingTemplate.convertAndSend("/topic/queue", "UPDATE");

        return PatientCheckInDto.fromEntity(checkIn);
    }

    @Transactional
    public PatientCheckInDto markInProgress(UUID checkInId) {
        PatientCheckIn checkIn = checkInRepository.findById(checkInId)
                .orElseThrow(() -> new ResourceNotFoundException("CheckIn", "id", checkInId));

        if (checkIn.getStatus() != PatientCheckIn.Status.CALLED &&
            checkIn.getStatus() != PatientCheckIn.Status.CHECKED_IN) {
            throw new BadRequestException("Patient must be CHECKED_IN or CALLED to start. Current: " + checkIn.getStatus());
        }

        checkIn.setStatus(PatientCheckIn.Status.IN_PROGRESS);
        checkIn.setSeenTime(LocalDateTime.now());
        if (checkIn.getCalledTime() == null) {
            checkIn.setCalledTime(LocalDateTime.now());
        }
        checkIn = checkInRepository.save(checkIn);

        // Update appointment treatment status and start time
        Appointment appointment = checkIn.getAppointment();
        if (appointment != null) {
            appointment.setStatus(Appointment.Status.IN_TREATMENT);
            if (appointment.getTreatmentStartTime() == null) {
                appointment.setTreatmentStartTime(LocalDateTime.now());
            }
            appointmentRepository.save(appointment);
        }

        auditLogService.log("QUEUE_START", "PatientCheckIn", checkIn.getId().toString(),
                "Dentist started seeing patient " + checkIn.getPatient().getFullName());

        messagingTemplate.convertAndSend("/topic/queue", "UPDATE");

        return PatientCheckInDto.fromEntity(checkIn);
    }

    @Transactional
    public PatientCheckInDto completeVisit(UUID checkInId) {
        PatientCheckIn checkIn = checkInRepository.findById(checkInId)
                .orElseThrow(() -> new ResourceNotFoundException("CheckIn", "id", checkInId));

        if (checkIn.getStatus() == PatientCheckIn.Status.COMPLETED) {
            throw new BadRequestException("Visit is already completed");
        }

        checkIn.setStatus(PatientCheckIn.Status.COMPLETED);
        checkIn.setCompletedTime(LocalDateTime.now());
        if (checkIn.getSeenTime() == null) checkIn.setSeenTime(LocalDateTime.now());
        if (checkIn.getCalledTime() == null) checkIn.setCalledTime(LocalDateTime.now());
        checkIn = checkInRepository.save(checkIn);

        // Auto-sync appointment status to COMPLETED and set treatment end time
        Appointment appointment = checkIn.getAppointment();
        if (appointment != null) {
            if (appointment.getStatus() != Appointment.Status.COMPLETED) {
                appointment.setStatus(Appointment.Status.COMPLETED);
            }
            if (appointment.getTreatmentEndTime() == null) {
                appointment.setTreatmentEndTime(LocalDateTime.now());
            }
            // Free remaining slot time
            LocalDateTime now = LocalDateTime.now();
            if (now.isAfter(appointment.getStartTime()) && now.isBefore(appointment.getEndTime())) {
                appointment.setEndTime(now);
            }
            appointmentRepository.save(appointment);
            log.info("Auto-synced appointment {} to COMPLETED via queue completion", appointment.getId());
        }

        auditLogService.log("QUEUE_COMPLETE", "PatientCheckIn", checkIn.getId().toString(),
                "Visit completed for " + checkIn.getPatient().getFullName());

        // Notify receptionists that treatment has ended and next patient can be called
        try {
            notificationService.sendToReceptionists(
                    "Treatment Ended - Next Patient Ready",
                    checkIn.getPatient().getFullName() + " has completed treatment. Next patient in queue can now be called.",
                    Notification.Type.QUEUE_UPDATE,
                    "/waiting-room.html"
            );
            
            // Also notify the dentist who was treating the patient
            if (checkIn.getAppointment() != null && checkIn.getAppointment().getDentist() != null) {
                notificationService.sendToUser(
                        checkIn.getAppointment().getDentist().getId(),
                        "Treatment Completed",
                        "You have completed treatment for " + checkIn.getPatient().getFullName() + ". Patient discharged.",
                        Notification.Type.QUEUE_UPDATE,
                        "/index.html"
                );
            }
        } catch (Exception e) {
            log.warn("Failed to send treatment completion notifications: {}", e.getMessage());
        }

        messagingTemplate.convertAndSend("/topic/queue", "UPDATE");

        return PatientCheckInDto.fromEntity(checkIn);
    }

    @Transactional
    public PatientCheckInDto markNoShow(UUID checkInId) {
        PatientCheckIn checkIn = checkInRepository.findById(checkInId)
                .orElseThrow(() -> new ResourceNotFoundException("CheckIn", "id", checkInId));

        checkIn.setStatus(PatientCheckIn.Status.NO_SHOW);
        checkIn.setCompletedTime(LocalDateTime.now());
        checkIn = checkInRepository.save(checkIn);

        // Auto-sync appointment status to NO_SHOW
        Appointment appointment = checkIn.getAppointment();
        if (appointment.getStatus() != Appointment.Status.NO_SHOW) {
            appointment.setStatus(Appointment.Status.NO_SHOW);
            appointmentRepository.save(appointment);
            log.info("Auto-synced appointment {} to NO_SHOW via queue", appointment.getId());
        }

        auditLogService.log("QUEUE_NO_SHOW", "PatientCheckIn", checkIn.getId().toString(),
                "Marked no-show for " + checkIn.getPatient().getFullName());

        messagingTemplate.convertAndSend("/topic/queue", "UPDATE");

        return PatientCheckInDto.fromEntity(checkIn);
    }

    @Transactional(readOnly = true)
    public List<PatientCheckInDto> getCurrentQueue() {
        LocalDateTime start = LocalDate.now().atStartOfDay();
        LocalDateTime end = start.plusDays(1);
        return checkInRepository.findActiveQueue(start, end).stream()
                .map(PatientCheckInDto::fromEntity)
                .collect(Collectors.toList());
    }

    /**
     * Get only the queue entries assigned to a specific dentist.
     */
    @Transactional(readOnly = true)
    public List<PatientCheckInDto> getDentistQueue(UUID dentistId) {
        LocalDateTime start = LocalDate.now().atStartOfDay();
        LocalDateTime end = start.plusDays(1);
        return checkInRepository.findActiveDentistQueue(dentistId, start, end).stream()
                .map(PatientCheckInDto::fromEntity)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public QueueStatusDto getQueueStats() {
        LocalDateTime dayStart = LocalDate.now().atStartOfDay();
        LocalDateTime dayEnd = LocalDate.now().atTime(LocalTime.MAX);

        List<PatientCheckIn> todayCheckins = checkInRepository.findTodayOrderByCheckInTimeAsc(dayStart, dayEnd);

        int waiting = (int) todayCheckins.stream().filter(c -> c.getStatus() == PatientCheckIn.Status.CHECKED_IN).count();
        int called = (int) todayCheckins.stream().filter(c -> c.getStatus() == PatientCheckIn.Status.CALLED).count();
        int inProgress = (int) todayCheckins.stream().filter(c -> c.getStatus() == PatientCheckIn.Status.IN_PROGRESS).count();
        int completed = (int) todayCheckins.stream().filter(c -> c.getStatus() == PatientCheckIn.Status.COMPLETED).count();

        long avgWait = getAverageWaitTime();

        return QueueStatusDto.builder()
                .patientsWaiting(waiting)
                .patientsCalled(called)
                .patientsInProgress(inProgress)
                .patientsCompletedToday(completed)
                .averageWaitTimeMinutes(avgWait)
                .totalInQueue(waiting + called + inProgress)
                .build();
    }

    @Transactional(readOnly = true)
    public PatientCheckInDto getCheckInForAppointment(UUID appointmentId) {
        return checkInRepository.findByAppointmentId(appointmentId)
                .map(PatientCheckInDto::fromEntity)
                .orElse(null);
    }

    @Transactional(readOnly = true)
    public long getAverageWaitTime() {
        List<PatientCheckIn> recent = checkInRepository.findRecentCompleted();
        if (recent.isEmpty()) return 0;

        // Take last 20
        List<PatientCheckIn> sample = recent.stream().limit(20).collect(Collectors.toList());
        long totalMinutes = 0;
        int count = 0;
        for (PatientCheckIn c : sample) {
            if (c.getCheckInTime() != null && c.getSeenTime() != null) {
                totalMinutes += java.time.Duration.between(c.getCheckInTime(), c.getSeenTime()).toMinutes();
                count++;
            }
        }
        return count > 0 ? totalMinutes / count : 0;
    }

    @Transactional
    public PatientCheckInDto registerWalkIn(QuickWalkInRequest request, UUID checkedInByUserId) {
        // Check if walk-in is during working hours (unless marked as emergency)
        LocalTime now = LocalTime.now();
        LocalTime workStart = LocalTime.of(8, 0);  // 8:00 AM
        LocalTime workEnd = LocalTime.of(16, 0);   // 4:00 PM

        if (!request.isEmergency() && (now.isBefore(workStart) || now.isAfter(workEnd))) {
            throw new BadRequestException("Walk-in appointments are only allowed during working hours (8:00 AM - 4:00 PM). Please mark as emergency if this is an urgent case.");
        }

        Patient patientObj;
        Optional<Patient> existing = patientRepository.findByFirstNameIgnoreCaseAndLastNameIgnoreCaseAndPhoneAndDeletedAtIsNull(
                request.getFirstName().trim(), request.getLastName().trim(), request.getPhone().trim()
        );
        if (existing.isPresent()) {
            patientObj = existing.get();

            // Update patient details
            patientObj.setFirstName(request.getFirstName());
            patientObj.setLastName(request.getLastName());
            patientObj.setDateOfBirth(request.getDateOfBirth());
            patientObj.setGender(request.getGender());
            patientObj.setEmail(request.getEmail());
            patientObj.setAddress(request.getAddress());
            patientObj.setNationality(request.getNationality());
            patientObj.setOccupation(request.getOccupation());
            patientObj.setEmergencyContact(request.getEmergencyContact());
            patientObj.setReferralSource(request.getReferralSource());

            patientObj = patientRepository.save(patientObj);
        } else {
            com.dentaflow.dto.PatientRequestDto patDto = new com.dentaflow.dto.PatientRequestDto();
            patDto.setFirstName(request.getFirstName());
            patDto.setLastName(request.getLastName());
            patDto.setDateOfBirth(request.getDateOfBirth());
            patDto.setGender(request.getGender());
            patDto.setPhone(request.getPhone());
            patDto.setEmail(request.getEmail());
            patDto.setAddress(request.getAddress());
            patDto.setNationality(request.getNationality());
            patDto.setOccupation(request.getOccupation());
            patDto.setEmergencyContact(request.getEmergencyContact());
            patDto.setContactPreference(Patient.ContactPreference.PHONE);
            patDto.setReferralSource(request.getReferralSource());

            com.dentaflow.dto.PatientResponseDto res = patientService.createPatient(patDto);
            patientObj = patientRepository.findById(res.getId()).orElseThrow();
        }

        User dentist = userRepository.findById(request.getDentistId())
                .orElseThrow(() -> new ResourceNotFoundException("Dentist", "id", request.getDentistId()));

        LocalDateTime start = LocalDateTime.now();
        LocalDateTime end = start.plusMinutes(30);

        Appointment appointment = Appointment.builder()
                .patient(patientObj)
                .dentist(dentist)
                .startTime(start)
                .endTime(end)
                .reason(request.getReasonForVisit())
                .priority(request.isEmergency() ? Appointment.Priority.EMERGENCY : Appointment.Priority.ROUTINE)
                .isEmergency(request.isEmergency())
                .emergencyReason(request.getEmergencyReason())
                .notes(request.getNotes())
                .xRayOnly(request.isXRayOnly())
                .status(Appointment.Status.WAITING)
                .arrivalTime(start)
                .build();
        appointment = appointmentRepository.save(appointment);

        QueueConfiguration config = getOrCreateConfig();
        LocalDate today = LocalDate.now();
        List<PatientCheckIn> activeQueue = checkInRepository.findActiveQueue(today.atStartOfDay(), today.plusDays(1).atStartOfDay());
        int nextPosition = activeQueue.isEmpty() ? 1 : activeQueue.get(activeQueue.size() - 1).getQueuePosition() + 1;

        User checkedInBy = null;
        if (checkedInByUserId != null) {
            checkedInBy = userRepository.findById(checkedInByUserId).orElse(null);
        }

        PatientCheckIn checkIn = PatientCheckIn.builder()
                .appointment(appointment)
                .patient(patientObj)
                .checkInTime(start)
                .status(PatientCheckIn.Status.CHECKED_IN)
                .queuePosition(nextPosition)
                .notes(request.getNotes())
                .checkedInBy(checkedInBy)
                .build();

        checkIn = checkInRepository.save(checkIn);

        auditLogService.log("QUEUE_WALK_IN", "PatientCheckIn", checkIn.getId().toString(),
                "Registered and checked in walk-in patient " + patientObj.getFullName() + ", queue position: " + nextPosition);

        messagingTemplate.convertAndSend("/topic/queue", "UPDATE");

        return PatientCheckInDto.fromEntity(checkIn);
    }

    @Transactional(readOnly = true)
    public QueueConfigurationDto getConfig() {
        QueueConfiguration config = getOrCreateConfig();
        return QueueConfigurationDto.fromEntity(config);
    }

    @Transactional
    public QueueConfigurationDto updateConfig(QueueConfigurationDto dto) {
        QueueConfiguration config = getOrCreateConfig();
        config.setMaxQueueSize(dto.getMaxQueueSize());
        config.setEstimatedMinutesPerVisit(dto.getEstimatedMinutesPerVisit());
        config.setAllowWalkIns(dto.isAllowWalkIns());
        config.setAutoCallNext(dto.isAutoCallNext());
        config = configRepository.save(config);
        auditLogService.log("QUEUE_CONFIG_UPDATE", "QueueConfiguration", config.getId().toString(),
                "Updated queue configuration: max size=" + config.getMaxQueueSize());
        return QueueConfigurationDto.fromEntity(config);
    }

    private QueueConfiguration getOrCreateConfig() {
        return configRepository.findAll().stream()
                .findFirst()
                .orElseGet(() -> {
                    QueueConfiguration c = QueueConfiguration.builder()
                            .maxQueueSize(50)
                            .estimatedMinutesPerVisit(30)
                            .build();
                    return configRepository.save(c);
                });
    }

    @Transactional(readOnly = true)
    public List<KioskQueueEntryDto> getKioskQueue() {
        LocalDateTime start = LocalDate.now().atStartOfDay();
        LocalDateTime end = start.plusDays(1);
        return checkInRepository.findActiveQueue(start, end).stream()
                .map(entity -> {
                    String first = entity.getPatient().getFirstName();
                    String last = entity.getPatient().getLastName();
                    String lastInitial = (last != null && !last.isEmpty()) ? last.substring(0, 1) + "." : "";
                    String privacyName = first + " " + lastInitial;
                    
                    return KioskQueueEntryDto.builder()
                            .patientName(privacyName)
                            .queuePosition(entity.getQueuePosition())
                            .status(entity.getStatus())
                            .dentistName("Dr. " + entity.getAppointment().getDentist().getLastName())
                            .build();
                })
                .collect(Collectors.toList());
    }

    @lombok.Getter
    @lombok.Setter
    @lombok.Builder
    @lombok.AllArgsConstructor
    public static class KioskQueueEntryDto {
        private String patientName;
        private int queuePosition;
        private PatientCheckIn.Status status;
        private String dentistName;
    }
}
