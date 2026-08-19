package com.dentaflow.controller.notification;

import com.dentaflow.dto.ApiResponse;
import com.dentaflow.dto.NotificationDto;
import com.dentaflow.dto.AppointmentDueNotificationDto;
import com.dentaflow.repository.UserRepository;
import com.dentaflow.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;
    private final UserRepository userRepository;

    /**
     * Get unread notifications for the currently authenticated user.
     * Used by the notification bell in the header.
     */
    @GetMapping("/mine")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<NotificationDto>> getMyNotifications() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String username = auth.getName();
        return userRepository.findByUsernameAndDeletedAtIsNull(username)
                .map(user -> ApiResponse.success(notificationService.getUnreadNotifications(user.getId())))
                .orElse(ApiResponse.success(List.of()));
    }

    @GetMapping("/unread/{userId}")
    @PreAuthorize("hasAuthority('BASIC_LOGIN') or hasRole('SUPER_ADMIN')")
    public ApiResponse<List<NotificationDto>> getUnread(@PathVariable UUID userId) {
        return ApiResponse.success(notificationService.getUnreadNotifications(userId));
    }

    @PutMapping("/{id}/read")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<String> markAsRead(@PathVariable UUID id) {
        notificationService.markAsRead(id);
        return ApiResponse.success("Notification marked as read");
    }

    @PutMapping("/mine/read-all")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<String> markAllAsRead() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String username = auth.getName();
        userRepository.findByUsernameAndDeletedAtIsNull(username)
                .ifPresent(user -> notificationService.markAllAsRead(user.getId()));
        return ApiResponse.success("All notifications marked as read");
    }

    /**
     * Get appointments due in the next 5 minutes for the current user.
     * Used for global persistent appointment notifications.
     */
    @GetMapping("/due-appointments")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<AppointmentDueNotificationDto>> getDueAppointments() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String username = auth.getName();
        return userRepository.findByUsernameAndDeletedAtIsNull(username)
                .map(user -> ApiResponse.success(notificationService.getDueAppointments(user.getId())))
                .orElse(ApiResponse.success(List.of()));
    }

    /**
     * Dismiss an appointment due notification for the current user.
     */
    @PostMapping("/dismiss/{appointmentId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<String> dismissAppointmentNotification(@PathVariable UUID appointmentId) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String username = auth.getName();
        userRepository.findByUsernameAndDeletedAtIsNull(username)
                .ifPresent(user -> notificationService.dismissAppointmentNotification(user.getId(), appointmentId));
        return ApiResponse.success("Notification dismissed");
    }

    /**
     * Admin only: Dismiss an appointment due notification globally for all users.
     * This will sync across all admin sessions via WebSocket.
     */
    @PostMapping("/dismiss-global/{appointmentId}")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN')")
    public ApiResponse<String> dismissAppointmentNotificationGlobally(@PathVariable UUID appointmentId) {
        notificationService.dismissAppointmentNotificationGlobally(appointmentId);
        return ApiResponse.success("Notification dismissed globally");
    }
}
