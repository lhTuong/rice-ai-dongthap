package vn.dongthap.riceai.common;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum ErrorCode {
    VALIDATION_ERROR(HttpStatus.BAD_REQUEST, "Dữ liệu đầu vào không hợp lệ"),
    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "Yêu cầu không hợp lệ"),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "Chưa xác thực hoặc phiên đăng nhập hết hạn"),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "Số điện thoại hoặc mật khẩu không chính xác"),
    TOKEN_REVOKED(HttpStatus.UNAUTHORIZED, "Phiên đăng nhập đã bị thu hồi"),
    INVALID_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED, "Refresh token không hợp lệ hoặc đã được sử dụng"),
    ACCOUNT_DISABLED(HttpStatus.FORBIDDEN, "Tài khoản đã bị khóa"),
    FORBIDDEN(HttpStatus.FORBIDDEN, "Bạn không có quyền thực hiện thao tác này"),
    TENANT_ACCESS_DENIED(HttpStatus.FORBIDDEN, "Không được phép truy cập dữ liệu của Hợp tác xã khác"),
    RESOURCE_NOT_FOUND(HttpStatus.NOT_FOUND, "Không tìm thấy dữ liệu yêu cầu"),
    DUPLICATE_RESOURCE(HttpStatus.CONFLICT, "Dữ liệu đã tồn tại trong hệ thống"),
    ACTIVE_CROP_EXISTS(HttpStatus.CONFLICT, "Thửa ruộng đang có mùa vụ hoạt động, vui lòng thu hoạch trước khi tạo vụ mới"),
    FILE_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE, "Kích thước ảnh vượt quá giới hạn 10 MB"),
    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Chỉ hỗ trợ định dạng ảnh JPEG, PNG hoặc WebP"),
    STORAGE_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Không thể lưu trữ hoặc truy xuất tệp trên MinIO"),
    EXTERNAL_SERVICE_ERROR(HttpStatus.BAD_GATEWAY, "Lỗi kết nối dịch vụ bên ngoài"),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Đã xảy ra lỗi hệ thống");

    private final HttpStatus status;
    private final String defaultMessage;

    ErrorCode(HttpStatus status, String defaultMessage) {
        this.status = status;
        this.defaultMessage = defaultMessage;
    }
}
