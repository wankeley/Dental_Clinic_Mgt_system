package com.dentaflow.security;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Date;

/**
 * Lightweight Token utility without external dependencies.
 * Uses Base64 encoding for simple demonstration authorization.
 */
@Component
public class TokenUtils {

    // Pseudo-token format: Base64(username:role:expirationTime)
    public String generateToken(UserDetails userDetails) {
        String role = userDetails.getAuthorities().stream()
                .findFirst()
                .map(Object::toString)
                .orElse("USER");
        long expirationTime = System.currentTimeMillis() + (1000 * 60 * 60 * 24); // 24 hours
        String payload = userDetails.getUsername() + ":" + role + ":" + expirationTime;
        return Base64.getEncoder().encodeToString(payload.getBytes(StandardCharsets.UTF_8));
    }

    public String extractUsername(String token) {
        try {
            String decoded = new String(Base64.getDecoder().decode(token), StandardCharsets.UTF_8);
            return decoded.split(":")[0];
        } catch (Exception e) {
            return null;
        }
    }

    public String extractRole(String token) {
        try {
            String decoded = new String(Base64.getDecoder().decode(token), StandardCharsets.UTF_8);
            return decoded.split(":")[1];
        } catch (Exception e) {
            return null;
        }
    }

    public boolean validateToken(String token, UserDetails userDetails) {
        try {
            String decoded = new String(Base64.getDecoder().decode(token), StandardCharsets.UTF_8);
            String[] parts = decoded.split(":");
            if (parts.length != 3) return false;

            String username = parts[0];
            long expirationTime = Long.parseLong(parts[2]);

            return username.equals(userDetails.getUsername()) && expirationTime > System.currentTimeMillis();
        } catch (Exception e) {
            return false;
        }
    }
}
