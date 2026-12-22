package vn.dongthap.riceai.notification;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.fcm")
public class FcmProperties {
    private boolean enabled = false;
    private String credentialsPath;
}
