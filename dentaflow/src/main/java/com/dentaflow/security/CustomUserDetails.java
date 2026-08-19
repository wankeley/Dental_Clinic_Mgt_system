package com.dentaflow.security;

import com.dentaflow.domain.user.Permission;
import com.dentaflow.domain.user.Role;
import com.dentaflow.domain.user.User;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Getter
@Slf4j
public class CustomUserDetails implements UserDetails {

    private final UUID id;
    private final String username;
    private final String password;
    private final String firstName;
    private final String lastName;
    private final String email;
    private final boolean enabled;
    private final boolean accountLocked;
    private final Collection<? extends GrantedAuthority> authorities;

    public CustomUserDetails(User user) {
        this.id = user.getId();
        this.username = user.getUsername();
        this.password = user.getPassword();
        this.firstName = user.getFirstName();
        this.lastName = user.getLastName();
        this.email = user.getEmail();
        this.enabled = user.isEnabled();
        this.accountLocked = user.isAccountLocked();

        // Collect both ROLE_ authorities and individual permission authorities
        // Use try-catch to handle lazy loading issues
        Set<SimpleGrantedAuthority> authSet = new HashSet<>();
        try {
            log.debug("Processing authorities for user: {}", user.getUsername());
            if (user.getRoles() != null) {
                log.debug("User has {} role(s)", user.getRoles().size());
                for (Role role : user.getRoles()) {
                    // Add role authority
                    String roleAuth = "ROLE_" + role.getName();
                    authSet.add(new SimpleGrantedAuthority(roleAuth));
                    log.debug("Added role authority: {}", roleAuth);
                    
                    // Add permission authorities
                    if (role.getPermissions() != null) {
                        log.debug("Role {} has {} permission(s)", role.getName(), role.getPermissions().size());
                        for (Permission perm : role.getPermissions()) {
                            authSet.add(new SimpleGrantedAuthority(perm.getName()));
                            log.debug("Added permission authority: {}", perm.getName());
                        }
                    } else {
                        log.warn("Role {} has null permissions!", role.getName());
                    }
                }
            } else {
                log.warn("User {} has null roles!", user.getUsername());
            }
        } catch (Exception e) {
            log.error("Error loading authorities for user {}: {}", user.getUsername(), e.getMessage(), e);
        }
        
        log.info("User {} loaded with {} total authorities", user.getUsername(), authSet.size());
        authSet.forEach(auth -> log.debug("  - {}", auth.getAuthority()));
        this.authorities = authSet;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return !accountLocked;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    public String getFullName() {
        return firstName + " " + lastName;
    }
}
