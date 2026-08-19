package com.dentaflow.security;

import com.dentaflow.domain.user.User;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Utility class for RBAC permission checking at the service layer.
 * Provides methods to check user permissions programmatically in services and repositories.
 */
@Component
@Slf4j
public class RbacUtils {

    /**
     * Get the current authenticated user's principal (CustomUserDetails)
     */
    public CustomUserDetails getCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof CustomUserDetails) {
            return (CustomUserDetails) auth.getPrincipal();
        }
        return null;
    }

    /**
     * Check if current user has a specific permission
     */
    public boolean hasPermission(String permission) {
        CustomUserDetails user = getCurrentUser();
        if (user == null) {
            return false;
        }
        return user.getAuthorities().stream()
                .anyMatch(auth -> auth.getAuthority().equals(permission));
    }

    /**
     * Check if current user has any of the given permissions
     */
    public boolean hasAnyPermission(String... permissions) {
        if (permissions == null || permissions.length == 0) {
            return false;
        }
        for (String permission : permissions) {
            if (hasPermission(permission)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Check if current user has all of the given permissions
     */
    public boolean hasAllPermissions(String... permissions) {
        if (permissions == null || permissions.length == 0) {
            return false;
        }
        for (String permission : permissions) {
            if (!hasPermission(permission)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Check if current user has a specific role
     */
    public boolean hasRole(String role) {
        CustomUserDetails user = getCurrentUser();
        if (user == null) {
            return false;
        }
        return user.getAuthorities().stream()
                .anyMatch(auth -> auth.getAuthority().equals("ROLE_" + role));
    }

    /**
     * Check if current user has any of the given roles
     */
    public boolean hasAnyRole(String... roles) {
        if (roles == null || roles.length == 0) {
            return false;
        }
        for (String role : roles) {
            if (hasRole(role)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Get current user's ID
     */
    public String getCurrentUserId() {
        CustomUserDetails user = getCurrentUser();
        if (user != null) {
            return user.getId().toString();
        }
        return null;
    }

    /**
     * Check if current user is SUPER_ADMIN
     */
    public boolean isSuperAdmin() {
        return hasRole("SUPER_ADMIN");
    }

    /**
     * Check if current user is a dentist
     */
    public boolean isDentist() {
        return hasRole("DENTIST");
    }

    /**
     * Check if current user is a receptionist
     */
    public boolean isReceptionist() {
        return hasRole("RECEPTIONIST");
    }

    /**
     * Enforce permission - throws exception if user doesn't have permission
     */
    public void enforcePermission(String permission) throws SecurityException {
        if (!hasPermission(permission)) {
            log.warn("Permission denied for user. Required: {}", permission);
            throw new SecurityException("User does not have required permission: " + permission);
        }
    }

    /**
     * Enforce role - throws exception if user doesn't have role
     */
    public void enforceRole(String role) throws SecurityException {
        if (!hasRole(role)) {
            log.warn("Role denied for user. Required: {}", role);
            throw new SecurityException("User does not have required role: " + role);
        }
    }
}
