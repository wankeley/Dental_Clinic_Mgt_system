package com.dentaflow.controller;

import com.dentaflow.domain.appointment.SystemEvent;
import com.dentaflow.domain.resource.Resource;
import com.dentaflow.dto.ApiResponse;
import com.dentaflow.repository.ResourceRepository;
import com.dentaflow.repository.SystemEventRepository;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/system-events")
@RequiredArgsConstructor
public class SystemEventController {

    private final SystemEventRepository systemEventRepository;
    private final ResourceRepository resourceRepository;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<SystemEventDto>> getSystemEvents(
            @RequestParam LocalDateTime from,
            @RequestParam LocalDateTime to) {
        List<SystemEventDto> dtos = systemEventRepository.findByStartTimeBetweenOrderByStartTimeAsc(from, to)
                .stream()
                .map(SystemEventDto::fromEntity)
                .collect(java.util.stream.Collectors.toList());
        return ApiResponse.success(dtos);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('SYSTEM_EVENT_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<SystemEventDto> createEvent(@RequestBody SystemEventRequest request) {
        Resource resource = resourceRepository.findById(request.getResourceId())
                .orElseThrow(() -> new RuntimeException("Resource not found"));

        if (systemEventRepository.existsConflictingEvent(resource.getId(), request.getStartTime(), request.getEndTime())) {
            throw new RuntimeException("Conflict: Resource already blocked during this time");
        }

        SystemEvent event = SystemEvent.builder()
                .resource(resource)
                .startTime(request.getStartTime())
                .endTime(request.getEndTime())
                .title(request.getTitle())
                .description(request.getDescription())
                .eventType(request.getEventType() != null ? request.getEventType() : SystemEvent.EventType.BLOCKED_TIME)
                .build();

        return ApiResponse.created("System event created", SystemEventDto.fromEntity(systemEventRepository.save(event)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('SYSTEM_EVENT_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<Void> deleteEvent(@PathVariable UUID id) {
        SystemEvent event = systemEventRepository.findById(id).orElseThrow();
        event.softDelete();
        systemEventRepository.save(event);
        return ApiResponse.success("System event deleted", null);
    }

    @Data
    @lombok.Builder
    public static class SystemEventDto {
        private UUID id;
        private Long resourceId;
        private String resourceName;
        private LocalDateTime startTime;
        private LocalDateTime endTime;
        private String title;
        private String description;
        private SystemEvent.EventType eventType;

        public static SystemEventDto fromEntity(SystemEvent event) {
            return SystemEventDto.builder()
                    .id(event.getId())
                    .resourceId(event.getResource() != null ? event.getResource().getId() : null)
                    .resourceName(event.getResource() != null ? event.getResource().getName() : null)
                    .startTime(event.getStartTime())
                    .endTime(event.getEndTime())
                    .title(event.getTitle())
                    .description(event.getDescription())
                    .eventType(event.getEventType())
                    .build();
        }
    }

    @Data
    public static class SystemEventRequest {
        private Long resourceId;
        private LocalDateTime startTime;
        private LocalDateTime endTime;
        private String title;
        private String description;
        private SystemEvent.EventType eventType;
    }
}
