package com.dentaflow.service.admin;

import com.dentaflow.audit.AuditLogService;
import com.dentaflow.domain.user.Role;
import com.dentaflow.domain.user.User;
import com.dentaflow.dto.*;
import com.dentaflow.exception.BadRequestException;
import com.dentaflow.exception.ResourceNotFoundException;
import com.dentaflow.repository.RoleRepository;
import com.dentaflow.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserManagementService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLogService;

    // ─────────────────────────────────────────────────────────────────────────
    // CREATE
    // ─────────────────────────────────────────────────────────────────────────

    @Transactional
    public UserDto createUser(CreateUserRequest request) {
        if (userRepository.existsByUsername(request.getUsername())) {
            throw new BadRequestException("Username is already taken: " + request.getUsername());
        }
        if (request.getEmail() != null && !request.getEmail().isBlank()
                && userRepository.existsByEmail(request.getEmail())) {
            throw new BadRequestException("Email is already registered: " + request.getEmail());
        }

        Role role = roleRepository.findByName(request.getRoleName())
                .orElseThrow(() -> new ResourceNotFoundException("Role", "name", request.getRoleName()));

        User user = User.builder()
                .username(request.getUsername())
                .firstName(request.getFirstName())
                .lastName(request.getLastName())
                .email(request.getEmail())
                .phone(request.getPhone())
                .password(passwordEncoder.encode(request.getPassword()))
                .enabled(true)
                .accountLocked(false)
                .roles(new HashSet<>())
                .build();
        user.getRoles().add(role);

        User saved = userRepository.save(user);
        log.info("Created user '{}' with role '{}'", saved.getUsername(), role.getName());

        auditLogService.log("USER_CREATED", "User", saved.getId().toString(),
                "User '" + saved.getUsername() + "' created with role '" + role.getName() + "'");

        return UserDto.fromEntity(saved);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // READ
    // ─────────────────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<UserDto> getAllUsers() {
        return userRepository.findAll().stream()
                .filter(u -> !u.isDeleted())
                .sorted(Comparator.comparing(
                        u -> u.getCreatedAt() != null ? u.getCreatedAt() : java.time.LocalDateTime.MIN,
                        Comparator.reverseOrder()))
                .map(UserDto::fromEntity)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public UserDto getUserById(UUID id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", id));
        return UserDto.fromEntity(user);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // UPDATE
    // ─────────────────────────────────────────────────────────────────────────

    @Transactional
    public UserDto updateUser(UUID id, UpdateUserRequest request) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", id));

        if (request.getFirstName() != null) {
            user.setFirstName(request.getFirstName());
        }
        if (request.getLastName() != null) {
            user.setLastName(request.getLastName());
        }
        if (request.getEmail() != null) {
            user.setEmail(request.getEmail());
        }
        if (request.getPhone() != null) {
            user.setPhone(request.getPhone());
        }
        if (request.getRoleName() != null && !request.getRoleName().isBlank()) {
            Role newRole = roleRepository.findByName(request.getRoleName())
                    .orElseThrow(() -> new ResourceNotFoundException("Role", "name", request.getRoleName()));
            user.getRoles().clear();
            user.getRoles().add(newRole);
        }
        if (request.getEnabled() != null) {
            user.setEnabled(request.getEnabled());
        }
        if (request.getAccountLocked() != null) {
            user.setAccountLocked(request.getAccountLocked());
            // If unlocking the account, also reset failed attempts
            if (!request.getAccountLocked()) {
                user.resetFailedLoginAttempts();
            }
        }

        User saved = userRepository.save(user);
        log.info("Updated user '{}'", saved.getUsername());

        auditLogService.log("USER_UPDATED", "User", saved.getId().toString(),
                "User '" + saved.getUsername() + "' profile updated");

        return UserDto.fromEntity(saved);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // DELETE (soft)
    // ─────────────────────────────────────────────────────────────────────────

    @Transactional
    public void deleteUser(UUID id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", id));

        user.softDelete();
        userRepository.save(user);
        log.info("Soft-deleted user '{}'", user.getUsername());

        auditLogService.log("USER_DELETED", "User", user.getId().toString(),
                "User '" + user.getUsername() + "' soft-deleted");
    }

    // ─────────────────────────────────────────────────────────────────────────
    // PASSWORD MANAGEMENT
    // ─────────────────────────────────────────────────────────────────────────

    @Transactional
    public void changePassword(UUID userId, ChangePasswordRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));

        // Verify the current password is correct
        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPassword())) {
            throw new BadRequestException("Current password is incorrect");
        }

        // Verify new password and confirm password match
        if (!request.getNewPassword().equals(request.getConfirmPassword())) {
            throw new BadRequestException("Passwords do not match");
        }

        // Ensure the new password is actually different from the current one
        if (passwordEncoder.matches(request.getNewPassword(), user.getPassword())) {
            throw new BadRequestException("New password must be different from the current password");
        }

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);
        log.info("Password changed for user '{}'", user.getUsername());

        auditLogService.log("PASSWORD_CHANGED", "User", user.getId().toString(),
                "Password changed for user '" + user.getUsername() + "'");
    }

    @Transactional
    public void adminResetPassword(ResetPasswordRequest request) {
        User user = userRepository.findById(request.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", request.getUserId()));

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        user.resetFailedLoginAttempts();
        user.setAccountLocked(false);
        userRepository.save(user);
        log.info("Admin reset password for user '{}'", user.getUsername());

        auditLogService.log("PASSWORD_RESET_BY_ADMIN", "User", user.getId().toString(),
                "Password administratively reset for user '" + user.getUsername() + "'");
    }

    // ─────────────────────────────────────────────────────────────────────────
    // STATUS MANAGEMENT
    // ─────────────────────────────────────────────────────────────────────────

    @Transactional
    public UserDto toggleUserStatus(UUID id, boolean enable) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", id));

        user.setEnabled(enable);
        if (enable) {
            // Clear lock state when explicitly re-enabling an account
            user.setAccountLocked(false);
            user.resetFailedLoginAttempts();
        }

        User saved = userRepository.save(user);
        String action = enable ? "USER_ENABLED" : "USER_DISABLED";
        log.info("User '{}' {}", saved.getUsername(), enable ? "enabled" : "disabled");

        auditLogService.log(action, "User", saved.getId().toString(),
                "User '" + saved.getUsername() + "' was " + (enable ? "enabled" : "disabled"));

        return UserDto.fromEntity(saved);
    }

    @Transactional
    public UserDto unlockAccount(UUID id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", id));

        user.setAccountLocked(false);
        user.resetFailedLoginAttempts();

        User saved = userRepository.save(user);
        log.info("Account unlocked for user '{}'", saved.getUsername());

        auditLogService.log("ACCOUNT_UNLOCKED", "User", saved.getId().toString(),
                "Account unlocked for user '" + saved.getUsername() + "'");

        return UserDto.fromEntity(saved);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // ROLE QUERIES
    // ─────────────────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<RoleDto> getAllRoles() {
        // Fetch all non-deleted users once to avoid N+1 count queries
        List<User> allActiveUsers = userRepository.findAll().stream()
                .filter(u -> !u.isDeleted())
                .collect(Collectors.toList());

        return roleRepository.findAll().stream()
                .map(role -> {
                    int userCount = (int) allActiveUsers.stream()
                            .filter(u -> u.getRoles().stream()
                                    .anyMatch(r -> r.getId().equals(role.getId())))
                            .count();

                    return RoleDto.builder()
                            .id(role.getId())
                            .name(role.getName())
                            .description(role.getDescription())
                            .permissions(role.getPermissions().stream()
                                    .map(p -> new RoleDto.PermissionDto(
                                            p.getId(),
                                            p.getName(),
                                            p.getDescription(),
                                            p.getModule()))
                                    .sorted((a, b) -> {
                                        int cmp = 0;
                                        if (a.getModule() != null && b.getModule() != null) {
                                            cmp = a.getModule().compareTo(b.getModule());
                                        }
                                        return cmp != 0 ? cmp : a.getName().compareTo(b.getName());
                                    })
                                    .collect(Collectors.toList()))
                            .userCount(userCount)
                            .build();
                })
                .sorted(Comparator.comparing(RoleDto::getName))
                .collect(Collectors.toList());
    }
}
