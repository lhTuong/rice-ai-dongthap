package vn.dongthap.riceai.notification;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import vn.dongthap.riceai.common.BusinessException;
import vn.dongthap.riceai.common.ErrorCode;
import vn.dongthap.riceai.cooperative.Cooperative;
import vn.dongthap.riceai.cooperative.CooperativeRepository;
import vn.dongthap.riceai.cooperative.CooperativeService;
import vn.dongthap.riceai.notification.NotificationDtos.CreateNotificationRequest;
import vn.dongthap.riceai.security.CustomUserDetails;
import vn.dongthap.riceai.user.Role;
import vn.dongthap.riceai.user.User;
import vn.dongthap.riceai.user.UserRepository;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationCoopIsolationAndFcmTest {

    @Mock private SeasonalNotificationRepository notificationRepository;
    @Mock private NotificationReceiptRepository receiptRepository;
    @Mock private CooperativeRepository cooperativeRepository;
    @Mock private CooperativeService cooperativeService;
    @Mock private UserRepository userRepository;
    @Mock private FcmPushService fcmPushService;

    @InjectMocks private NotificationService notificationService;

    private final CustomUserDetails laiVungAdmin = new CustomUserDetails(User.builder()
            .id(2L).phone("0901000001").role(Role.COOP_ADMIN).cooperativeId(1L).isActive(true).build());

    @Test
    void coopAdmin_cannotSendNotificationToAnotherCooperative() {
        assertThatThrownBy(() -> notificationService.sendToCooperative(
                new CreateNotificationRequest(2L, NotificationCategory.SOAKING_SEED, "Ngâm giống", "Nội dung", "DX_2027"),
                laiVungAdmin))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.TENANT_ACCESS_DENIED);
    }

    @Test
    void coopAdmin_sendsOnlyToFarmersOfOwnCooperative() {
        Cooperative lv = Cooperative.builder().id(1L).name("HTX Lai Vung").build();
        User f4 = User.builder().id(4L).fcmToken("tok-4").build();
        User f5 = User.builder().id(5L).fcmToken(null).build();

        when(cooperativeService.findEntity(1L)).thenReturn(lv);
        when(notificationRepository.save(any(SeasonalNotification.class))).thenAnswer(inv -> {
            SeasonalNotification n = inv.getArgument(0);
            n.setId(20L);
            return n;
        });
        when(userRepository.findActiveFarmersByCooperativeId(1L)).thenReturn(List.of(f4, f5));
        when(fcmPushService.sendToToken(any(), any(), any(), any())).thenReturn(true);
        when(fcmPushService.getModeLabel()).thenReturn("MOCK_LOG");

        var res = notificationService.sendToCooperative(
                new CreateNotificationRequest(1L, NotificationCategory.SOAKING_SEED, "Lịch ngâm giống", "Ngâm giống OM18", "DX_2026_2027"),
                laiVungAdmin);

        assertThat(res.recipientCount()).isEqualTo(2);
        assertThat(res.sentCount()).isEqualTo(2);
        assertThat(res.fcmMode()).isEqualTo("MOCK_LOG");
        verify(receiptRepository, times(2)).save(any(NotificationReceipt.class));
        verify(fcmPushService).sendToToken(eq("tok-4"), any(), any(), any());
    }
}
