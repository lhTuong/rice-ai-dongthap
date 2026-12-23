package vn.dongthap.riceai.storage;

import io.minio.GetPresignedObjectUrlArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.http.Method;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import vn.dongthap.riceai.common.BusinessException;
import vn.dongthap.riceai.common.ErrorCode;

import java.io.InputStream;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class MinioStorageService {

    public static final long MAX_IMAGE_BYTES = 10L * 1024L * 1024L;
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter YEAR_MONTH_FMT = DateTimeFormatter.ofPattern("yyyy/MM");

    private static final Map<String, String> ALLOWED_CONTENT_TYPES = Map.of(
            "image/jpeg", "jpg",
            "image/jpg", "jpg",
            "image/png", "png",
            "image/webp", "webp"
    );

    private final MinioClient minioClient;
    private final MinioProperties properties;

    public String getImagesBucket() {
        return properties.getImagesBucket();
    }

    public String getGradcamBucket() {
        return properties.getGradcamBucket();
    }

    public String uploadDiagnosisImage(Long coopId, Long fieldId, String jobId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Vui lòng chọn tệp ảnh lá lúa cần chẩn đoán");
        }
        if (file.getSize() > MAX_IMAGE_BYTES) {
            throw new BusinessException(ErrorCode.FILE_TOO_LARGE);
        }

        String rawContentType = file.getContentType();
        String contentType = rawContentType != null ? rawContentType.trim().toLowerCase() : "";
        String ext = ALLOWED_CONTENT_TYPES.get(contentType);
        if (ext == null) {
            throw new BusinessException(ErrorCode.UNSUPPORTED_MEDIA_TYPE);
        }

        String yearMonth = LocalDate.now(VN_ZONE).format(YEAR_MONTH_FMT);
        String objectKey = String.format("%s/coop-%d/field-%d/%s.%s", yearMonth, coopId, fieldId, jobId, ext);
        String normalizedType = "image/jpg".equals(contentType) ? "image/jpeg" : contentType;

        try (InputStream is = file.getInputStream()) {
            String safeOriginalName = sanitizeMetadataFilename(file.getOriginalFilename());
            minioClient.putObject(PutObjectArgs.builder()
                    .bucket(properties.getImagesBucket())
                    .object(objectKey)
                    .stream(is, file.getSize(), -1)
                    .contentType(normalizedType)
                    .userMetadata(Map.of("original-filename", safeOriginalName))
                    .build());
            return objectKey;
        } catch (Exception ex) {
            log.error("MinIO upload failed for key={}", objectKey, ex);
            throw new BusinessException(ErrorCode.STORAGE_ERROR, "Lỗi tải ảnh lên MinIO");
        }
    }

    private String sanitizeMetadataFilename(String raw) {
        if (!StringUtils.hasText(raw)) {
            return "leaf.jpg";
        }
        String normalized = Normalizer.normalize(raw, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .replaceAll("[^a-zA-Z0-9._-]", "_");
        if (normalized.length() > 120) {
            normalized = normalized.substring(normalized.length() - 120);
        }
        return normalized.isEmpty() ? "leaf.jpg" : normalized;
    }

    public String getPresignedUrl(String bucket, String objectKey) {
        if (!StringUtils.hasText(objectKey)) {
            return null;
        }
        try {
            return minioClient.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                    .method(Method.GET)
                    .bucket(bucket)
                    .object(objectKey)
                    .expiry(properties.getPresignedExpiryMinutes(), TimeUnit.MINUTES)
                    .build());
        } catch (Exception ex) {
            log.warn("Không thể tạo presigned URL cho {}/{}: {}", bucket, objectKey, ex.getMessage());
            return null;
        }
    }

    public void deleteObject(String bucket, String objectKey) {
        if (!StringUtils.hasText(objectKey)) {
            return;
        }
        try {
            minioClient.removeObject(RemoveObjectArgs.builder()
                    .bucket(bucket)
                    .object(objectKey)
                    .build());
        } catch (Exception ex) {
            log.warn("Không thể xóa đối tượng MinIO {}/{}: {}", bucket, objectKey, ex.getMessage());
        }
    }
}
