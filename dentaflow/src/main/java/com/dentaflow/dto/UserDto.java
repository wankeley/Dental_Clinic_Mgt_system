package com.dentaflow.dto;

import com.dentaflow.domain.user.Role;
import com.dentaflow.domain.user.User;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserDto {

    private UUID id;
    private String username;
    private String firstName;
    private String lastName;
    private String email;
    private String phone;
    private boolean enabled;
    private boolean accountLocked;
    private int failedLoginAttempts;
    private LocalDateTime createdAt;
    private String createdBy;
    private List<RoleSummaryDto> roles;

    public static UserDto fromEntity(User user) {
        return UserDto.builder()
                .id(user.getId())
                .username(user.getUsername())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .email(user.getEmail())
                .phone(user.getPhone())
                .enabled(user.isEnabled())
                .accountLocked(user.isAccountLocked())
                .failedLoginAttempts(user.getFailedLoginAttempts())
                .createdAt(user.getCreatedAt())
                .createdBy(user.getCreatedBy())
                .roles(user.getRoles().stream()
                        .map(RoleSummaryDto::fromRole)
                        .sorted((a, b) -> a.getName().compareToIgnoreCase(b.getName()))
                        .collect(Collectors.toList()))
                .build();
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RoleSummaryDto {
        private UUID id;
        private String name;
        private String description;

        public static RoleSummaryDto fromRole(Role role) {
            return new RoleSummaryDto(role.getId(), role.getName(), role.getDescription());
        }
    }
}
