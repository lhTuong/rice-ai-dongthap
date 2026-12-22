package vn.dongthap.riceai.notification;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.dongthap.riceai.common.BusinessException;
import vn.dongthap.riceai.common.ErrorCode;
import vn.dongthap.riceai.common.PageResponse;
import vn.dongthap.riceai.cooperative.Cooperative;
import vn.dongthap.riceai.cooperative.CooperativeRepository;
import vn.dongthap.riceai.cooperative.CooperativeService;
import vn.dongthap.riceai.notification.NotificationDtos.*;
import vn.dongthap.riceai.security.CustomUserDetails;
import vn.dongthap.riceai.security.SecurityUtils;
import vn.dongthap.riceai.user.User;
import vn.dongthap.riceai.user.UserRepository;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private final SeasonalNotificationRepository notificationRepository;
    private final NotificationReceiptRepository receiptRepository;
    private final CooperativeRepository cooperativeRepository;
    private final CooperativeService cooperativeService;
    private final UserRepository userRepository;
    private final FcmPushService fcmPushService;

    @Transactional
    public NotificationSentResponse sendToCooperative(CreateNotificationRequest req, CustomUserDetails currentUser) {
        Long targetCoopId;
        if (SecurityUtils.isCoopAdmin(currentUser)) {
            if (currentUser.getCooperativeId() == null) {
                throw new BusinessException(ErrorCode.FORBIDDEN, "Tài khoản quản trị HTX chưa gắn HTX");
            }
            if (req.cooperativeId() != null && !req.cooperativeId().equals(currentUser.getCooperativeId())) {
                throw new BusinessException(ErrorCode.TENANT_ACCESS_DENIED);
            }
            targetCoopId = currentUser.getCooperativeId();
        } else {
            if (req.cooperativeId() == null) {
                throw new BusinessException(ErrorCode.VALIDATION_ERROR, "SYSTEM_ADMIN phải chỉ định cooperativeId");
            }
            targetCoopId = req.cooperativeId();
        }

        Cooperative coop = cooperativeService.findEntity(targetCoopId);

        SeasonalNotification notification = SeasonalNotification.builder()
                .cooperativeId(coop.getId())
                .createdBy(currentUser.getId())
                .category(req.category())
                .title(req.title().trim())
                .body(req.body().trim())
                .seasonCode(req.seasonCode())
                .build();
        SeasonalNotification saved = notificationRepository.save(notification);

        List<User> recipients = userRepository.findActiveFarmersByCooperativeId(coop.getId());
        long sentCount = 0;
        long failedCount = 0;

        Map<String, String> payload = Map.of(
                "type", "SEASONAL_NOTIFICATION",
                "notificationId", String.valueOf(saved.getId()),
                "cooperativeId", String.valueOf(coop.getId()),
                "category", saved.getCategory().name()
        );

        for (User farmer : recipients) {
            boolean ok = fcmPushService.sendToToken(farmer.getFcmToken(), saved.getTitle(), saved.getBody(), payload);
            if (ok) {
                sentCount++;
            } else {
                failedCount++;
            }
            receiptRepository.save(NotificationReceipt.builder()
                    .notificationId(saved.getId())
                    .userId(farmer.getId())
                    .deliveryStatus(ok ? DeliveryStatus.SENT : DeliveryStatus.FAILED)
                    .isRead(false)
                    .build());
        }

        return NotificationSentResponse.builder()
                .id(saved.getId())
                .cooperativeId(coop.getId())
                .cooperativeName(coop.getName())
                .createdBy(saved.getCreatedBy())
                .category(saved.getCategory())
                .title(saved.getTitle())
                .body(saved.getBody())
                .seasonCode(saved.getSeasonCode())
                .recipientCount(recipients.size())
                .sentCount(sentCount)
                .failedCount(failedCount)
                .readCount(0)
                .fcmMode(fcmPushService.getModeLabel())
                .sentAt(saved.getSentAt())
                .build();
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationSentResponse> listSent(
            CustomUserDetails currentUser,
            Long requestedCoopId,
            Pageable pageable) {
        Page<SeasonalNotification> page;
        if (SecurityUtils.isCoopAdmin(currentUser)) {
            if (requestedCoopId != null && !requestedCoopId.equals(currentUser.getCooperativeId())) {
                throw new BusinessException(ErrorCode.TENANT_ACCESS_DENIED);
            }
            page = notificationRepository.findByCooperativeIdOrderBySentAtDescIdDesc(
                    currentUser.getCooperativeId(), pageable);
        } else if (requestedCoopId != null) {
            page = notificationRepository.findByCooperativeIdOrderBySentAtDescIdDesc(requestedCoopId, pageable);
        } else {
            page = notificationRepository.findAllByOrderBySentAtDescIdDesc(pageable);
        }

        Map<Long, Cooperative> coopMap = cooperativeRepository.findAllById(
                        page.getContent().stream().map(SeasonalNotification::getCooperativeId).collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(Cooperative::getId, Function.identity()));

        return PageResponse.from(page, n -> {
            Cooperative c = coopMap.get(n.getCooperativeId());
            return NotificationSentResponse.builder()
                    .id(n.getId())
                    .cooperativeId(n.getCooperativeId())
                    .cooperativeName(c != null ? c.getName() : null)
                    .createdBy(n.getCreatedBy())
                    .category(n.getCategory())
                    .title(n.getTitle())
                    .body(n.getBody())
                    .seasonCode(n.getSeasonCode())
                    .recipientCount(receiptRepository.countByNotificationId(n.getId()))
                    .sentCount(receiptRepository.countByNotificationIdAndDeliveryStatus(n.getId(), DeliveryStatus.SENT))
                    .failedCount(receiptRepository.countByNotificationIdAndDeliveryStatus(n.getId(), DeliveryStatus.FAILED))
                    .readCount(receiptRepository.countByNotificationIdAndIsReadTrue(n.getId()))
                    .fcmMode(fcmPushService.getModeLabel())
                    .sentAt(n.getSentAt())
                    .build();
        });
    }

    @Transactional(readOnly = true)
    public InboxResponse getFarmerInbox(CustomUserDetails currentUser, Pageable pageable) {
        long unread = receiptRepository.countByUserIdAndIsReadFalse(currentUser.getId());
        Page<NotificationReceipt> receipts = receiptRepository.findByUserIdOrderByCreatedAtDescIdDesc(
                currentUser.getId(), pageable);

        Map<Long, SeasonalNotification> notifMap = notificationRepository.findAllById(
                        receipts.getContent().stream().map(NotificationReceipt::getNotificationId).collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(SeasonalNotification::getId, Function.identity()));

        Map<Long, Cooperative> coopMap = cooperativeRepository.findAllById(
                        notifMap.values().stream().map(SeasonalNotification::getCooperativeId).collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(Cooperative::getId, Function.identity()));

        PageResponse<InboxNotificationItem> pageRes = PageResponse.from(receipts, r -> {
            SeasonalNotification n = notifMap.get(r.getNotificationId());
            Cooperative c = n != null ? coopMap.get(n.getCooperativeId()) : null;
            return InboxNotificationItem.builder()
                    .notificationId(r.getNotificationId())
                    .cooperativeId(n != null ? n.getCooperativeId() : null)
                    .cooperativeName(c != null ? c.getName() : null)
                    .category(n != null ? n.getCategory() : NotificationCategory.GENERAL)
                    .title(n != null ? n.getTitle() : "")
                    .body(n != null ? n.getBody() : "")
                    .seasonCode(n != null ? n.getSeasonCode() : null)
                    .isRead(Boolean.TRUE.equals(r.getIsRead()))
                    .readAt(r.getReadAt())
                    .sentAt(n != null ? n.getSentAt() : r.getCreatedAt())
                    .build();
        });

        return InboxResponse.builder()
                .unreadCount(unread)
                .notifications(pageRes)
                .build();
    }

    @Transactional
    public void markAsRead(Long notificationId, CustomUserDetails currentUser) {
        NotificationReceipt receipt = receiptRepository.findByNotificationIdAndUserId(notificationId, currentUser.getId())
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Không tìm thấy thông báo trong hộp thư của bạn"));
        if (!Boolean.TRUE.equals(receipt.getIsRead())) {
            receipt.setIsRead(true);
            receipt.setReadAt(Instant.now());
            receiptRepository.save(receipt);
        }
    }
}
