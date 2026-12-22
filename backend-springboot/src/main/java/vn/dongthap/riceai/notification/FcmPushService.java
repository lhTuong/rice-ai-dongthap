package vn.dongthap.riceai.notification;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.Notification;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import vn.dongthap.riceai.user.UserRepository;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class FcmPushService {

    private final FcmProperties properties;
    private final UserRepository userRepository;
    private volatile boolean firebaseReady = false;

    @PostConstruct
    public void init() {
        if (!properties.isEnabled()) {
            log.info("FCM đang chạy ở chế độ Fallback Mock/Log (app.fcm.enabled=false).");
            return;
        }
        if (!StringUtils.hasText(properties.getCredentialsPath())) {
            log.warn("FCM đã bật nhưng thiếu app.fcm.credentials-path — tự động chuyển về Mock/Log.");
            return;
        }
        Path path = Path.of(properties.getCredentialsPath());
        if (!Files.exists(path)) {
            log.warn("Không tìm thấy tệp serviceAccountKey.json tại {} — tự động chuyển về Mock/Log.", path);
            return;
        }
        try (FileInputStream stream = new FileInputStream(path.toFile())) {
            if (FirebaseApp.getApps().isEmpty()) {
                FirebaseOptions options = FirebaseOptions.builder()
                        .setCredentials(GoogleCredentials.fromStream(stream))
                        .build();
                FirebaseApp.initializeApp(options);
            }
            firebaseReady = true;
            log.info("Đã khởi tạo Firebase Admin SDK thành công từ {}", path);
        } catch (IOException ex) {
            log.error("Lỗi khởi tạo Firebase Admin SDK — chuyển về Mock/Log.", ex);
        }
    }

    public String getModeLabel() {
        return firebaseReady ? "LIVE" : "MOCK_LOG";
    }

    public boolean sendToToken(String fcmToken, String title, String body, Map<String, String> data) {
        if (!firebaseReady || !StringUtils.hasText(fcmToken)) {
            log.info("[FCM-MOCK] token={} | title='{}' | body='{}' | data={}",
                    StringUtils.hasText(fcmToken) ? "present" : "missing", title, body, data);
            return true;
        }
        try {
            Message.Builder builder = Message.builder()
                    .setToken(fcmToken)
                    .setNotification(Notification.builder().setTitle(title).setBody(body).build());
            if (data != null && !data.isEmpty()) {
                builder.putAllData(data);
            }
            String messageId = FirebaseMessaging.getInstance().send(builder.build());
            log.info("Đã gửi Push FCM thành công: messageId={}", messageId);
            return true;
        } catch (Exception ex) {
            log.warn("Gửi Push FCM thất bại: {}", ex.getMessage());
            return false;
        }
    }

    public boolean sendToUser(Long userId, String title, String body, Map<String, String> data) {
        return userRepository.findById(userId)
                .map(u -> sendToToken(u.getFcmToken(), title, body, data))
                .orElseGet(() -> {
                    log.debug("Không tìm thấy userId={} để gửi FCM", userId);
                    return false;
                });
    }
}
