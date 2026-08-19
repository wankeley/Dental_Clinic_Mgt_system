package com.dentaflow.controller;

import com.dentaflow.domain.user.User;
import com.dentaflow.dto.ApiResponse;
import com.dentaflow.dto.ChangePasswordRequest;
import com.dentaflow.exception.ResourceNotFoundException;
import com.dentaflow.repository.UserRepository;
import com.dentaflow.security.TokenUtils;
import com.dentaflow.service.admin.UserManagementService;
import jakarta.validation.Valid;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final TokenUtils tokenUtils;
    private final UserManagementService userManagementService;
    private final UserRepository userRepository;

    // ─────────────────────────────────────────────────────────────────────────
    // LOGIN
    // ─────────────────────────────────────────────────────────────────────────

    @PostMapping("/login")
    public ApiResponse<AuthResponse> login(@RequestBody LoginRequest request) {
        Authentication auth = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        request.getUsername(), request.getPassword())
        );

        UserDetails userDetails = (UserDetails) auth.getPrincipal();
        String token = tokenUtils.generateToken(userDetails);

        return ApiResponse.success("Login successful",
                new AuthResponse(token, userDetails.getUsername()));
    }

    // ─────────────────────────────────────────────────────────────────────────
    // CHANGE OWN PASSWORD (authenticated user, no admin permission required)
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * POST /api/auth/change-password
     *
     * Allows any authenticated user to change their own password.
     * The caller must supply their current password for verification —
     * preventing privilege escalation via a stolen session token.
     */
    @PostMapping("/change-password")
    public ApiResponse<String> changeOwnPassword(
            @RequestBody @Valid ChangePasswordRequest request) {

        // Resolve the currently authenticated user from the security context
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String username = auth.getName();

        User user = userRepository.findByUsernameAndDeletedAtIsNull(username)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User", "username", username));

        userManagementService.changePassword(user.getId(), request);

        return ApiResponse.success("Password updated successfully");
    }

    // ─────────────────────────────────────────────────────────────────────────
    // GET CURRENT USER WITH PERMISSIONS (for frontend RBAC)
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * GET /api/auth/me
     *
     * Returns current authenticated user's information including roles and permissions.
     * Used by frontend to determine what UI elements to show.
     */
    @GetMapping("/me")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<CurrentUserResponse> getCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            throw new ResourceNotFoundException("User", "status", "not authenticated");
        }

        String username = auth.getName();
        User user = userRepository.findByUsernameAndDeletedAtIsNull(username)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User", "username", username));

        CurrentUserResponse response = CurrentUserResponse.fromUser(user, auth);
        System.out.println("[Security Debug] User: " + username + " | Authorities: " + auth.getAuthorities());
        return ApiResponse.success(response);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // INNER CLASSES
    // ─────────────────────────────────────────────────────────────────────────

    @Data
    public static class LoginRequest {
        private String username;
        private String password;
    }

    @Data
    public static class AuthResponse {
        private final String token;
        private final String username;
    }

    @Data
    public static class CurrentUserResponse {
        private String id;
        private String username;
        private String firstName;
        private String lastName;
        private String email;
        private java.util.List<String> roles;
        private java.util.List<String> permissions;

        public static CurrentUserResponse fromUser(User user, Authentication auth) {
            CurrentUserResponse response = new CurrentUserResponse();
            response.setId(user.getId().toString());
            response.setUsername(user.getUsername());
            response.setFirstName(user.getFirstName());
            response.setLastName(user.getLastName());
            response.setEmail(user.getEmail());

            // Extract roles and permissions from authentication authorities
            java.util.List<String> roles = new java.util.ArrayList<>();
            java.util.List<String> permissions = new java.util.ArrayList<>();

            auth.getAuthorities().forEach(authority -> {
                String name = authority.getAuthority();
                if (name.startsWith("ROLE_")) {
                    roles.add(name.substring(5)); // Remove ROLE_ prefix
                } else {
                    permissions.add(name);
                }
            });

            response.setRoles(roles);
            response.setPermissions(permissions);
            return response;
        }
    }
}
