package vn.dongthap.riceai.storage;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.minio")
public class MinioProperties {
    private String endpoint = "http://localhost:9000";
    private String accessKey = "rice_minio";
    private String secretKey = "rice_minio_2026";
    private String imagesBucket = "rice-images";
    private String gradcamBucket = "rice-gradcam";
    private int presignedExpiryMinutes = 60;
}
