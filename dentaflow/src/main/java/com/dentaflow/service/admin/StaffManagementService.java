package com.dentaflow.service.admin;

import com.dentaflow.audit.AuditLogService;
import com.dentaflow.domain.notification.Notification;
import com.dentaflow.domain.user.Role;
import com.dentaflow.domain.user.User;
import com.dentaflow.dto.admin.StaffActivitySlot;
import com.dentaflow.exception.BadRequestException;
import com.dentaflow.exception.ResourceNotFoundException;
import com.dentaflow.repository.RoleRepository;
import com.dentaflow.repository.UserRepository;
import com.dentaflow.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class StaffManagementService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;

    @Transactional
    public User onboardNewStaff(String username, String email, String roleName, UUID onboardedByAdminId) {
        if (userRepository.existsByUsername(username)) {
            throw new BadRequestException("Username already taken: " + username);
        }

        Role role = roleRepository.findByName(roleName)
                .orElseThrow(() -> new ResourceNotFoundException("Role", "name", roleName));

        User newUser = User.builder()
                .username(username)
                .firstName(username)
                .lastName("")
                .password(passwordEncoder.encode("TEMP_" + username + "_Change123!"))
                .email(email)
                .roles(Set.of(role))
                .enabled(true)
                .build();

        newUser = userRepository.save(newUser);

        auditLogService.log("STAFF_CREATED", "User", newUser.getId().toString(),
                "User " + username + " provisioned with role " + roleName);

        notificationService.sendToAdmins("New Staff Member Onboarded",
                username + " joined the system as " + roleName,
                Notification.Type.SYSTEM_ALERT, "/admin/staff");

        return newUser;
    }

    @Transactional
    public User changeStaffRole(UUID userId, String newRoleName, UUID adminId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));

        Role newRole = roleRepository.findByName(newRoleName)
                .orElseThrow(() -> new ResourceNotFoundException("Role", "name", newRoleName));

        String oldRoles = user.getRoles().stream().map(Role::getName).collect(Collectors.joining(", "));
        user.getRoles().clear();
        user.getRoles().add(newRole);
        user = userRepository.save(user);

        auditLogService.log("STAFF_ROLE_MUTATED", "User", user.getId().toString(),
                user.getUsername() + " changed from [" + oldRoles + "] to " + newRoleName);

        return user;
    }

    // RBAC visualization — shows all roles and their permission names
    public Map<String, List<String>> generateRbacMatrix() {
        return roleRepository.findAll().stream()
                .collect(Collectors.toMap(
                        Role::getName,
                        role -> role.getPermissions().stream()
                                .map(p -> p.getName())
                                .collect(Collectors.toList())
                ));
    }

    // Staff Activity Aggregator
    public List<StaffActivitySlot> getStaffActivityDashboard() {
        return userRepository.findAll().stream().map(u -> {
            String roleNames = u.getRoles().stream().map(Role::getName).collect(Collectors.joining(", "));
            return StaffActivitySlot.builder()
                    .userId(u.getId())
                    .username(u.getUsername())
                    .roleName(roleNames)
                    .isAccountActive(u.isEnabled())
                    .lastLoginTime(LocalDateTime.now().minusHours(2)) // Mock
                    .auditActionsLast24Hours(14)
                    .lastActionDescription("Updated Patient Profile")
                    .build();
        }).collect(Collectors.toList());
    }

    public List<User> getDentists() {
        return userRepository.findAll().stream()
                .filter(u -> !u.isDeleted() && u.isEnabled())
                .filter(u -> u.getRoles().stream().anyMatch(r -> r.getName().equals("DENTIST") || r.getName().equals("HYGIENIST")))
                .collect(Collectors.toList());
    }
}
