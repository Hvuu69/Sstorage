
package com.backend.Sstorage.common.notification;

import com.backend.Sstorage.common.web.PageResponse;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notifications")
@PreAuthorize(
        "hasAnyRole('WAREHOUSE_MANAGER', 'WAREHOUSE_STAFF')"
)
public class NotificationController {

    private final NotificationService service;

    public NotificationController(
            NotificationService service
    ) {
        this.service = service;
    }

    /**
     * Danh sách thông báo.
     *
     * type:
     * WORKFLOW
     * STOCKTAKE
     * INVENTORY
     * REQUEST
     *
     * unreadOnly: lọc trạng thái đọc độc lập.
     */
    @GetMapping
    public PageResponse<NotificationResponse> list(

            @RequestParam(defaultValue = "0")
            int page,

            @RequestParam(defaultValue = "15")
            int size,

            @RequestParam(defaultValue = "createdAt,desc")
            String sort,

            @RequestParam(defaultValue = "false")
            boolean unreadOnly,

            @RequestParam(required = false)
            String type
    ) {

        return service.list(
                page,
                size,
                sort,
                unreadOnly,
                type
        );
    }

    /**
     * Đếm thông báo chưa đọc theo loại.
     */
    @GetMapping("/unread-count")
    public Map<String, Long> unreadCount(
            @RequestParam(required = false)
            String type
    ) {

        return Map.of(
                "unreadCount",
                service.unreadCount(type)
        );
    }

    /**
     * Đánh dấu một thông báo đã đọc.
     */
    @PatchMapping("/{id}/read")
    public ResponseEntity<Void> markRead(
            @PathVariable UUID id
    ) {

        service.markRead(id);

        return ResponseEntity.noContent().build();
    }

    /**
     * Đánh dấu tất cả thông báo đã đọc
     * của tài khoản đang đăng nhập.
     */
    @PatchMapping("/read-all")
    public Map<String, Integer> markAllRead() {

        return Map.of(
                "updated",
                service.markAllRead()
        );
    }
}
