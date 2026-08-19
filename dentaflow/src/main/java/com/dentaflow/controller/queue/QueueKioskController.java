package com.dentaflow.controller.queue;

import com.dentaflow.dto.ApiResponse;
import com.dentaflow.service.QueueManagementService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Public kiosk endpoint — no authentication required.
 * Only exposes patient first name + last initial for privacy.
 */
@RestController
@RequestMapping("/api/public/queue")
@RequiredArgsConstructor
public class QueueKioskController {

    private final QueueManagementService queueService;

    @GetMapping("/kiosk")
    public ApiResponse<List<QueueManagementService.KioskQueueEntryDto>> getKioskQueue() {
        return ApiResponse.success(queueService.getKioskQueue());
    }
}
