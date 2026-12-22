package vn.dongthap.riceai.notification;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SeasonalNotificationRepository extends JpaRepository<SeasonalNotification, Long> {
    Page<SeasonalNotification> findByCooperativeIdOrderBySentAtDescIdDesc(Long cooperativeId, Pageable pageable);
    Page<SeasonalNotification> findAllByOrderBySentAtDescIdDesc(Pageable pageable);
}
