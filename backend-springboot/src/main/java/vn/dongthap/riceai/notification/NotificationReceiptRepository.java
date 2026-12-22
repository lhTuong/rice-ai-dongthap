package vn.dongthap.riceai.notification;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface NotificationReceiptRepository extends JpaRepository<NotificationReceipt, Long> {
    Page<NotificationReceipt> findByUserIdOrderByCreatedAtDescIdDesc(Long userId, Pageable pageable);
    long countByUserIdAndIsReadFalse(Long userId);
    Optional<NotificationReceipt> findByNotificationIdAndUserId(Long notificationId, Long userId);
    long countByNotificationId(Long notificationId);
    long countByNotificationIdAndDeliveryStatus(Long notificationId, DeliveryStatus status);
    long countByNotificationIdAndIsReadTrue(Long notificationId);
}
