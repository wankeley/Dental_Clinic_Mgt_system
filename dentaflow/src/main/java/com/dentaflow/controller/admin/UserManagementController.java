package com.dentaflow.controller.admin;

import com.dentaflow.dto.*;
import com.dentaflow.service.admin.UserManagementService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
public class UserManagementController {

    private final UserManagementService userManagementService;

    // ─────────────────────────────────────────────────────────────────────────
    // USER CRUD
    // ─────────────────────────────────────────────────────────────────────────

    @GetMapping
    @PreAuthorize("hasAuthority('USER_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<List<UserDto>> getAllUsers() {
        return ApiResponse.success(userManagementService.getAllUsers());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('USER_EDIT') or hasRole('SUPER_ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<UserDto> createUser(@RequestBody @Valid CreateUserRequest request) {
        UserDto created = userManagementService.createUser(request);
        return ApiResponse.created("User created successfully", created);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('USER_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<UserDto> getUserById(@PathVariable UUID id) {
        return ApiResponse.success(userManagementService.getUserById(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('USER_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<UserDto> updateUser(
            @PathVariable UUID id,
            @RequestBody UpdateUserRequest request) {
        return ApiResponse.success("User updated successfully",
                userManagementService.updateUser(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('USER_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<String> deleteUser(@PathVariable UUID id) {
        userManagementService.deleteUser(id);
        return ApiResponse.success("User deleted successfully");
    }

    // ─────────────────────────────────────────────────────────────────────────
    // PASSWORD MANAGEMENT
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Admin-initiated password change on behalf of a specific user.
     * Requires the caller to know the user's current password (self-service variant
     * for admins acting on their own account, or a trusted flow).
     */
    @PostMapping("/{id}/change-password")
    @PreAuthorize("hasAuthority('USER_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<String> changePassword(
            @PathVariable UUID id,
            @RequestBody @Valid ChangePasswordRequest request) {
        userManagementService.changePassword(id, request);
        return ApiResponse.success("Password changed successfully");
    }

    /**
     * Hard admin reset — does not require the old password.
     * Resets failed-login counter and unlocks the account automatically.
     */
    @PostMapping("/reset-password")
    @PreAuthorize("hasAuthority('USER_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<String> adminResetPassword(
            @RequestBody @Valid ResetPasswordRequest request) {
        userManagementService.adminResetPassword(request);
        return ApiResponse.success("Password reset successfully");
    }

    // ─────────────────────────────────────────────────────────────────────────
    // STATUS & LOCK MANAGEMENT
    // ─────────────────────────────────────────────────────────────────────────

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAuthority('USER_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<UserDto> toggleUserStatus(
            @PathVariable UUID id,
            @RequestParam boolean enable) {
        return ApiResponse.success(
                enable ? "User enabled successfully" : "User disabled successfully",
                userManagementService.toggleUserStatus(id, enable));
    }

    @PatchMapping("/{id}/unlock")
    @PreAuthorize("hasAuthority('USER_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<UserDto> unlockAccount(@PathVariable UUID id) {
        return ApiResponse.success("Account unlocked successfully",
                userManagementService.unlockAccount(id));
    }

    // ─────────────────────────────────────────────────────────────────────────
    // ROLE QUERIES
    // ─────────────────────────────────────────────────────────────────────────

    @GetMapping("/roles")
    @PreAuthorize("hasAuthority('USER_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<List<RoleDto>> getAllRoles() {
        return ApiResponse.success(userManagementService.getAllRoles());
    }
}
