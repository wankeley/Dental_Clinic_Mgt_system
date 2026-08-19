package com.dentaflow.controller;

import com.dentaflow.domain.appointment.TreatmentRoom;
import com.dentaflow.dto.ApiResponse;
import com.dentaflow.repository.TreatmentRoomRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/treatment-rooms")
@RequiredArgsConstructor
public class TreatmentRoomController {

    private final TreatmentRoomRepository treatmentRoomRepository;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<TreatmentRoom>> getActiveRooms() {
        return ApiResponse.success(treatmentRoomRepository.findByIsActiveTrue());
    }

    @PostMapping
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN')")
    public ApiResponse<TreatmentRoom> createRoom(@RequestBody TreatmentRoom room) {
        return ApiResponse.created("Room created", treatmentRoomRepository.save(room));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasRole('CLINIC_ADMIN')")
    public ApiResponse<TreatmentRoom> updateRoom(@PathVariable UUID id, @RequestBody TreatmentRoom room) {
        TreatmentRoom existing = treatmentRoomRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Room not found"));
        existing.setName(room.getName());
        existing.setIsActive(room.getIsActive());
        return ApiResponse.success("Room updated", treatmentRoomRepository.save(existing));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ApiResponse<Void> deleteRoom(@PathVariable UUID id) {
        treatmentRoomRepository.deleteById(id);
        return ApiResponse.success("Room deleted", null);
    }
}
