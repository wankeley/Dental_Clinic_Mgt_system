package com.dentaflow.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Small helper to resolve a display name for the currently authenticated user.
 */
public final class CurrentUser {

    private CurrentUser() {
    }

    public static String displayName() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return "System";
        Object principal = auth.getPrincipal();
        if (principal instanceof CustomUserDetails cud) {
            String full = cud.getFullName();
            if (full != null && !full.isBlank() && !full.contains("null")) return full.trim();
            return cud.getUsername();
        }
        return auth.getName();
    }
}
