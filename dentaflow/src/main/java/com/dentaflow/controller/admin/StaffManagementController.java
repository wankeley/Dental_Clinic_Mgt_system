package com.dentaflow.controller.admin;

import com.dentaflow.dto.ApiResponse;
import com.dentaflow.dto.UserDto;
import com.dentaflow.dto.admin.StaffActivitySlot;
import com.dentaflow.service.admin.StaffManagementService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/admin/staff")
@RequiredArgsConstructor
public class StaffManagementController {

    private final StaffManagementService staffService;

    @PostMapping("/onboard")
    @PreAuthorize("hasAuthority('USER_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<UserDto> onboardNewStaff(
            @RequestParam String username,
            @RequestParam String email,
            @RequestParam String roleName,
            @RequestParam UUID adminId) {

        return ApiResponse.created(
                "Onboarding Workflow Successfully Dispatched",
                UserDto.fromEntity(staffService.onboardNewStaff(username, email, roleName, adminId)));
    }

    @PutMapping("/{userId}/role")
    @PreAuthorize("hasAuthority('USER_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<UserDto> changeRole(
            @PathVariable UUID userId,
            @RequestParam String newRoleName,
            @RequestParam UUID adminId) {

        return ApiResponse.success(
                "Staff privileges modified",
                UserDto.fromEntity(staffService.changeStaffRole(userId, newRoleName, adminId)));
    }

    @GetMapping("/activity-dashboard")
    @PreAuthorize("hasAuthority('USER_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<List<StaffActivitySlot>> getStaffActivity() {
        return ApiResponse.success(staffService.getStaffActivityDashboard());
    }

    @GetMapping("/rbac-matrix")
    @PreAuthorize("hasAuthority('USER_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<Map<String, List<String>>> getRbacMatrix() {
        return ApiResponse.success(staffService.generateRbacMatrix());
    }

    @GetMapping("/dentists")
    @PreAuthorize("hasAuthority('APPOINTMENT_VIEW') or hasRole('SUPER_ADMIN')")
    public ApiResponse<List<UserDto>> getDentists() {
        return ApiResponse.success(
                staffService.getDentists().stream()
                        .map(UserDto::fromEntity)
                        .collect(Collectors.toList()));
    }
}
