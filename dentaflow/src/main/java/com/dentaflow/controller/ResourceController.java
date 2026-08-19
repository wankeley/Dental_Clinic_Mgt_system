package com.dentaflow.controller;

import com.dentaflow.domain.resource.Resource;
import com.dentaflow.dto.ApiResponse;
import com.dentaflow.repository.ResourceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/resources")
@RequiredArgsConstructor
public class ResourceController {

    private final ResourceRepository resourceRepository;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<Resource>> getAllResources() {
        return ApiResponse.success(resourceRepository.findAllByOrderByNameAsc());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('RESOURCE_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<Resource> createResource(@RequestBody Resource resource) {
        return ApiResponse.created("Resource created", resourceRepository.save(resource));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('RESOURCE_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<Resource> updateResource(@PathVariable Long id, @RequestBody Resource request) {
        Resource resource = resourceRepository.findById(id).orElseThrow(() -> new RuntimeException("Resource not found"));
        resource.setName(request.getName());
        resource.setType(request.getType());
        return ApiResponse.success("Resource updated", resourceRepository.save(resource));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('RESOURCE_EDIT') or hasRole('SUPER_ADMIN')")
    public ApiResponse<Void> deleteResource(@PathVariable Long id) {
        resourceRepository.deleteById(id);
        return ApiResponse.success("Resource deleted", null);
    }
}
