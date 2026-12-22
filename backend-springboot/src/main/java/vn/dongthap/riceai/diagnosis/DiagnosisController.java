package vn.dongthap.riceai.diagnosis;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import vn.dongthap.riceai.common.ApiResponse;
import vn.dongthap.riceai.common.PageResponse;
import vn.dongthap.riceai.diagnosis.DiagnosisDtos.*;
import vn.dongthap.riceai.security.SecurityUtils;

@RestController
@RequestMapping("/api/v1/diagnoses")
@RequiredArgsConstructor
@Tag(name = "7. Diagnoses (MinIO & RabbitMQ)", description = "Upload ảnh lá lúa lên MinIO, xử lý bất đồng bộ qua RabbitMQ + DLQ, 4 vùng quyết định nông học (có ngưỡng từ chối < 0.60) và hậu kiểm HTX")
public class DiagnosisController {

    private final DiagnosisService diagnosisService;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload ảnh lá lúa lên MinIO và đẩy job chẩn đoán vào RabbitMQ request.q (202 Accepted)")
    public ResponseEntity<ApiResponse<DiagnosisResponse>> submit(
            @RequestParam Long fieldId,
            @RequestPart("image") MultipartFile image,
            @RequestParam(required = false, defaultValue = "ONLINE") SourceMode sourceMode) {
        DiagnosisResponse res = diagnosisService.submitDiagnosis(
                fieldId, image, sourceMode, SecurityUtils.currentUser());
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(ApiResponse.ok("Đã tiếp nhận ảnh và đưa vào hàng đợi AI xử lý", res));
    }

    @GetMapping
    @Operation(summary = "Danh sách lịch sử chẩn đoán theo quyền (FARMER / COOP_ADMIN / SYSTEM_ADMIN)")
    public ApiResponse<PageResponse<DiagnosisResponse>> list(
            @RequestParam(required = false) Long fieldId,
            @RequestParam(required = false) DiagnosisStatus status,
            @RequestParam(required = false) AlertLevel alertLevel,
            @RequestParam(required = false) ReviewStatus reviewStatus,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        return ApiResponse.ok(diagnosisService.list(
                SecurityUtils.currentUser(), fieldId, status, alertLevel, reviewStatus,
                PageRequest.of(page, safeSize)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Chi tiết ca chẩn đoán kèm Presigned URL ảnh gốc, Grad-CAM++, cờ abstained và phác đồ 4 đúng")
    public ApiResponse<DiagnosisResponse> getById(@PathVariable Long id) {
        return ApiResponse.ok(diagnosisService.getById(id, SecurityUtils.currentUser()));
    }

    @PatchMapping("/{id}/review")
    @PreAuthorize("hasAnyRole('COOP_ADMIN', 'SYSTEM_ADMIN')")
    @Operation(summary = "[COOP_ADMIN / SYSTEM_ADMIN] Xác nhận (CONFIRMED) hoặc hiệu chỉnh (CORRECTED) ca chẩn đoán")
    public ApiResponse<DiagnosisResponse> review(
            @PathVariable Long id,
            @Valid @RequestBody ReviewDiagnosisRequest request) {
        return ApiResponse.ok("Đã cập nhật kết quả rà soát của cán bộ HTX",
                diagnosisService.reviewDiagnosis(id, request, SecurityUtils.currentUser()));
    }

    @PostMapping("/simulate-result")
    @PreAuthorize("hasRole('SYSTEM_ADMIN')")
    @Operation(summary = "[SYSTEM_ADMIN — Dev/Gate 1] Giả lập đẩy kết quả AI (hoặc poison message test DLQ) vào RabbitMQ result.q")
    public ApiResponse<Void> simulateResult(@RequestBody SimulateResultRequest request) {
        diagnosisService.simulateResult(request);
        return ApiResponse.ok("Đã đẩy message giả lập vào hàng đợi rice.diagnosis.result.q", null);
    }
}
