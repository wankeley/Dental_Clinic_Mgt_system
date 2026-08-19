package com.dentaflow.service;

import com.dentaflow.domain.notification.Notification;
import com.dentaflow.domain.user.Role;
import com.dentaflow.domain.user.User;
import com.dentaflow.dto.NotificationDto;
import com.dentaflow.dto.AppointmentDueNotificationDto;
import com.dentaflow.exception.ResourceNotFoundException;
import com.dentaflow.repository.NotificationRepository;
import com.dentaflow.repository.UserRepository;
import com.dentaflow.repository.AppointmentRepository;
import com.dentaflow.repository.DismissedAppointmentNotificationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final AppointmentRepository appointmentRepository;
    private final DismissedAppointmentNotificationRepository dismissedNotificationRepository;
    private final SimpMessagingTemplate messagingTemplate;

    /**
     * Send a notification to a specific user by their UUID.
     */
    @Transactional
    public void sendToUser(UUID userId, String title, String message, Notification.Type type, String actionUrl) {
        userRepository.findById(userId).ifPresent(user -> {
            Notification notification = Notification.builder()
                    .recipient(user)
                    .title(title)
                    .message(message)
                    .type(type)
                    .actionUrl(actionUrl)
                    .build();
            notificationRepository.save(notification);
        });
    }

    /**
     * Get all unread notifications for the currently authenticated user (by username).
     */
    @Transactional(readOnly = true)
    public List<NotificationDto> getMyNotifications(String username) {
        return userRepository.findByUsernameAndDeletedAtIsNull(username)
                .map(user -> notificationRepository.findByRecipientIdAndIsReadFalseOrderByCreatedAtDesc(user.getId())
                        .stream()
                        .map(NotificationDto::fromEntity)
                        .collect(Collectors.toList()))
                .orElse(java.util.Collections.emptyList());
    }

    @Transactional
    public void sendToAdmins(String title, String message, Notification.Type type, String actionUrl) {
        // Find all users with CLINIC_ADMIN or SUPER_ADMIN roles
        List<User> admins = userRepository.findAll().stream()
                .filter(u -> u.getRoles().stream().anyMatch(r ->
                        "CLINIC_ADMIN".equals(r.getName()) || "SUPER_ADMIN".equals(r.getName())))
                .collect(Collectors.toList());

        for (User admin : admins) {
            Notification notification = Notification.builder()
                    .recipient(admin)
                    .title(title)
                    .message(message)
                    .type(type)
                    .actionUrl(actionUrl)
                    .build();
            notificationRepository.save(notification);
        }
    }

    /**
     * Send a notification to all users with the RECEPTIONIST role.
     */
    @Transactional
    public void sendToReceptionists(String title, String message, Notification.Type type, String actionUrl) {
        List<User> receptionists = userRepository.findAll().stream()
                .filter(u -> u.getRoles().stream().anyMatch(r -> "RECEPTIONIST".equals(r.getName())))
                .collect(Collectors.toList());

        for (User receptionist : receptionists) {
            Notification notification = Notification.builder()
                    .recipient(receptionist)
                    .title(title)
                    .message(message)
                    .type(type)
                    .actionUrl(actionUrl)
                    .build();
            notificationRepository.save(notification);
        }
    }

    /**
     * Send a notification to all users with the DENTAL_ASSISTANT role.
     */
    @Transactional
    public void sendToDentalAssistants(String title, String message, Notification.Type type, String actionUrl) {
        List<User> assistants = userRepository.findAll().stream()
                .filter(u -> u.getRoles().stream().anyMatch(r -> "DENTAL_ASSISTANT".equals(r.getName())))
                .collect(Collectors.toList());

        for (User assistant : assistants) {
            Notification notification = Notification.builder()
                    .recipient(assistant)
                    .title(title)
                    .message(message)
                    .type(type)
                    .actionUrl(actionUrl)
                    .build();
            notificationRepository.save(notification);
        }
    }

    @Transactional(readOnly = true)
    public List<NotificationDto> getUnreadNotifications(UUID userId) {
        return notificationRepository.findByRecipientIdAndIsReadFalseOrderByCreatedAtDesc(userId)
                .stream()
                .map(NotificationDto::fromEntity)
                .collect(Collectors.toList());
    }

    @Transactional
    public void markAsRead(UUID notificationId) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification", "id", notificationId));
        notification.setRead(true);
        notificationRepository.save(notification);
    }

    /**
     * Mark all unread notifications as read for a given user.
     */
    @Transactional
    public void markAllAsRead(UUID userId) {
        List<Notification> unread = notificationRepository
                .findByRecipientIdAndIsReadFalseOrderByCreatedAtDesc(userId);
        unread.forEach(n -> n.setRead(true));
        notificationRepository.saveAll(unread);
    }

    /**
     * Get appointments due in the next 5 minutes for the current user.
     */
    @Transactional(readOnly = true)
    public List<AppointmentDueNotificationDto> getDueAppointments(UUID userId) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime fiveMinutesLater = now.plusMinutes(5);
        
        // Get appointments for the user (either as dentist or relevant to their role)
        User user = userRepository.findById(userId).orElse(null);
        if (user == null) {
            return List.of();
        }
        
        // Check if user is a dentist
        boolean isDentist = user.getRoles().stream()
                .anyMatch(r -> "DENTIST".equals(r.getName()));
        
        List<com.dentaflow.domain.appointment.Appointment> appointments;
        if (isDentist) {
            // Get dentist's appointments
            appointments = appointmentRepository.findByDentistIdAndStartTimeBetweenAndDeletedAtIsNull(
                    userId, now, fiveMinutesLater);
        } else {
            // For non-dentists (receptionists, admins), get all upcoming appointments
            appointments = appointmentRepository.findByStartTimeBetweenAndDeletedAtIsNull(
                    now, fiveMinutesLater);
        }
        
        // Filter out appointments that have been dismissed by this user
        List<UUID> dismissedAppointmentIds = dismissedNotificationRepository
                .findByUserId(userId)
                .stream()
                .map(com.dentaflow.domain.notification.DismissedAppointmentNotification::getAppointmentId)
                .collect(Collectors.toList());
        
        // Check for globally dismissed appointments
        List<UUID> globallyDismissedIds = dismissedNotificationRepository
                .findByGloballyDismissedTrue()
                .stream()
                .map(com.dentaflow.domain.notification.DismissedAppointmentNotification::getAppointmentId)
                .collect(Collectors.toList());
        
        return appointments.stream()
                .filter(appt -> !dismissedAppointmentIds.contains(appt.getId())
                             && !globallyDismissedIds.contains(appt.getId()))
                .map(appt -> {
                    long minutesUntilDue = ChronoUnit.MINUTES.between(now, appt.getStartTime());
                    return AppointmentDueNotificationDto.builder()
                            .appointmentId(appt.getId())
                            .patientName(appt.getPatient() != null ? appt.getPatient().getFullName() : "Unknown")
                            .dentistName(appt.getDentist() != null ? appt.getDentist().getFullName() : "Unknown")
                            .startTime(appt.getStartTime())
                            .endTime(appt.getEndTime())
                            .reason(appt.getReason())
                            .treatmentRoom(appt.getTreatmentRoom())
                            .minutesUntilDue((int) minutesUntilDue)
                            .globallyDismissed(globallyDismissedIds.contains(appt.getId()))
                            .build();
                })
                .collect(Collectors.toList());
    }

    /**
     * Dismiss an appointment due notification for the current user.
     */
    @Transactional
    public void dismissAppointmentNotification(UUID userId, UUID appointmentId) {
        // Check if already dismissed
        if (dismissedNotificationRepository.existsByUserIdAndAppointmentId(userId, appointmentId)) {
            return;
        }
        
        com.dentaflow.domain.notification.DismissedAppointmentNotification dismissed = 
                com.dentaflow.domain.notification.DismissedAppointmentNotification.builder()
                        .userId(userId)
                        .appointmentId(appointmentId)
                        .dismissedAt(LocalDateTime.now())
                        .globallyDismissed(false)
                        .build();
        
        dismissedNotificationRepository.save(dismissed);
    }

    /**
     * Admin only: Dismiss an appointment due notification globally for all users.
     * This will sync across all admin sessions via WebSocket.
     */
    @Transactional
    public void dismissAppointmentNotificationGlobally(UUID appointmentId) {
        // Check if already globally dismissed
        if (dismissedNotificationRepository.existsByAppointmentIdAndGloballyDismissedTrue(appointmentId)) {
            return;
        }
        
        // Mark as globally dismissed
        com.dentaflow.domain.notification.DismissedAppointmentNotification dismissed = 
                com.dentaflow.domain.notification.DismissedAppointmentNotification.builder()
                        .appointmentId(appointmentId)
                        .dismissedAt(LocalDateTime.now())
                        .globallyDismissed(true)
                        .build();
        
        dismissedNotificationRepository.save(dismissed);
        
        // Broadcast to all connected clients via WebSocket
        messagingTemplate.convertAndSend("/topic/appointment-notification-dismissed", appointmentId);
    }
}
