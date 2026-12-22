package vn.dongthap.riceai.notification;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.dongthap.riceai.common.ApiResponse;
import vn.dongthap.riceai.common.PageResponse;
import vn.dongthap.riceai.notification.NotificationDtos.*;
import vn.dongthap.riceai.security.SecurityUtils;

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
@Tag(name = "10. Notifications & FCM", description = "Thông báo mùa vụ cô lập theo HTX và Push Notification qua Firebase Cloud Messaging (có Fallback Mock/Log)")
public class NotificationController {

    private final NotificationService notificationService;

    @PostMapping
    @PreAuthorize("hasAnyRole('COOP_ADMIN', 'SYSTEM_ADMIN')")
    @Operation(summary = "[COOP_ADMIN / SYSTEM_ADMIN] Phát thông báo mùa vụ tới toàn bộ hộ nông dân trong HTX")
    public ResponseEntity<ApiResponse<NotificationSentResponse>> send(
            @Valid @RequestBody CreateNotificationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.created("Đã phát thông báo mùa vụ",
                        notificationService.sendToCooperative(request, SecurityUtils.currentUser())));
    }

    @GetMapping("/sent")
    @PreAuthorize("hasAnyRole('COOP_ADMIN', 'SYSTEM_ADMIN')")
    @Operation(summary = "[COOP_ADMIN / SYSTEM_ADMIN] Lịch sử thông báo đã phát và tỷ lệ đã đọc")
    public ApiResponse<PageResponse<NotificationSentResponse>> listSent(
            @RequestParam(required = false) Long cooperativeId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        return ApiResponse.ok(notificationService.listSent(
                SecurityUtils.currentUser(), cooperativeId, PageRequest.of(page, safeSize)));
    }

    @GetMapping("/inbox")
    @PreAuthorize("hasRole('FARMER')")
    @Operation(summary = "[FARMER] Hộp thư thông báo (gộp từ mọi HTX mà nông dân có ruộng)")
    public ApiResponse<InboxResponse> inbox(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        return ApiResponse.ok(notificationService.getFarmerInbox(
                SecurityUtils.currentUser(), PageRequest.of(page, safeSize)));
    }

    @PatchMapping("/{notificationId}/read")
    @PreAuthorize("hasRole('FARMER')")
    @Operation(summary = "[FARMER] Đánh dấu thông báo đã đọc")
    public ApiResponse<Void> markAsRead(@PathVariable Long notificationId) {
        notificationService.markAsRead(notificationId, SecurityUtils.currentUser());
        return ApiResponse.ok("Đã đánh dấu đã đọc", null);
    }
}
