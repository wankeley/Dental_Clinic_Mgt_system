package com.dentaflow.dto;

import com.dentaflow.domain.user.Role;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RoleDto {

    private UUID id;
    private String name;
    private String description;
    private List<PermissionDto> permissions;
    private int userCount;

    /**
     * Converts a Role entity to a RoleDto. userCount defaults to 0 — caller must set it separately
     * if user count information is required (e.g., in UserManagementService.getAllRoles()).
     */
    public static RoleDto fromEntity(Role role) {
        return RoleDto.builder()
                .id(role.getId())
                .name(role.getName())
                .description(role.getDescription())
                .permissions(role.getPermissions().stream()
                        .map(p -> new PermissionDto(
                                p.getId(),
                                p.getName(),
                                p.getDescription(),
                                p.getModule()))
                        .sorted((a, b) -> {
                            // Sort permissions by module then name for consistent ordering
                            int cmp = 0;
                            if (a.getModule() != null && b.getModule() != null) {
                                cmp = a.getModule().compareTo(b.getModule());
                            }
                            return cmp != 0 ? cmp : a.getName().compareTo(b.getName());
                        })
                        .collect(Collectors.toList()))
                .userCount(0)
                .build();
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PermissionDto {
        private UUID id;
        private String name;
        private String description;
        private String module;
    }
}
