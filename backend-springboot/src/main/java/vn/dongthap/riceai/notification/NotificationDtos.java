package vn.dongthap.riceai.notification;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Builder;
import vn.dongthap.riceai.common.PageResponse;

import java.time.Instant;

public final class NotificationDtos {

    private NotificationDtos() {
    }

    public record CreateNotificationRequest(
            Long cooperativeId,
            @NotNull NotificationCategory category,
            @NotBlank @Size(max = 200) String title,
            @NotBlank String body,
            @Size(max = 30) String seasonCode
    ) {}

    @Builder
    public record NotificationSentResponse(
            Long id,
            Long cooperativeId,
            String cooperativeName,
            Long createdBy,
            NotificationCategory category,
            String title,
            String body,
            String seasonCode,
            long recipientCount,
            long sentCount,
            long failedCount,
            long readCount,
            String fcmMode,
            Instant sentAt
    ) {}

    @Builder
    public record InboxNotificationItem(
            Long notificationId,
            Long cooperativeId,
            String cooperativeName,
            NotificationCategory category,
            String title,
            String body,
            String seasonCode,
            boolean isRead,
            Instant readAt,
            Instant sentAt
    ) {}

    @Builder
    public record InboxResponse(
            long unreadCount,
            PageResponse<InboxNotificationItem> notifications
    ) {}
}
