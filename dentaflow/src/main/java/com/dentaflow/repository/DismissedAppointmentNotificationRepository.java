package com.dentaflow.repository;

import com.dentaflow.domain.notification.DismissedAppointmentNotification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface DismissedAppointmentNotificationRepository extends JpaRepository<DismissedAppointmentNotification, UUID> {
    
    List<DismissedAppointmentNotification> findByUserId(UUID userId);
    
    List<DismissedAppointmentNotification> findByGloballyDismissedTrue();
    
    boolean existsByUserIdAndAppointmentId(UUID userId, UUID appointmentId);
    
    boolean existsByAppointmentIdAndGloballyDismissedTrue(UUID appointmentId);
}
