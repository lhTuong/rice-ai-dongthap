package vn.dongthap.riceai.protocol;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.dongthap.riceai.common.ApiResponse;
import vn.dongthap.riceai.protocol.ProtocolDtos.*;
import vn.dongthap.riceai.security.SecurityUtils;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "6. Diseases & 4-Right Protocols", description = "7 lớp bệnh Đồng Tháp, phác đồ khuyến nông '4 đúng' và lịch sử Audit Log bắt buộc")
public class ProtocolController {

    private final ProtocolService protocolService;

    @GetMapping("/diseases")
    @Operation(summary = "Danh sách 7 lớp bệnh/sâu hại trọng điểm tỉnh Đồng Tháp (public)")
    public ApiResponse<List<DiseaseClassResponse>> listDiseases() {
        return ApiResponse.ok(protocolService.listDiseases());
    }

    @GetMapping("/protocols")
    @Operation(summary = "Tra cứu phác đồ khuyến nông '4 đúng' (lọc diseaseClassId, severityLevel, isActive)")
    public ApiResponse<List<ProtocolResponse>> listProtocols(
            @RequestParam(required = false) Byte diseaseClassId,
            @RequestParam(required = false) SeverityLevel severityLevel,
            @RequestParam(required = false) Boolean isActive) {
        return ApiResponse.ok(protocolService.listProtocols(diseaseClassId, severityLevel, isActive));
    }

    @GetMapping("/protocols/{id}")
    @Operation(summary = "Chi tiết một phác đồ")
    public ApiResponse<ProtocolResponse> getById(@PathVariable Long id) {
        return ApiResponse.ok(protocolService.getById(id));
    }

    @PostMapping("/protocols")
    @PreAuthorize("hasRole('SYSTEM_ADMIN')")
    @Operation(summary = "[SYSTEM_ADMIN] Tạo mới phác đồ '4 đúng' (bắt buộc changeReason ghi Audit Log)")
    public ResponseEntity<ApiResponse<ProtocolResponse>> create(
            @Valid @RequestBody CreateProtocolRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.created("Tạo phác đồ thành công",
                        protocolService.create(request, SecurityUtils.currentUser())));
    }

    @PutMapping("/protocols/{id}")
    @PreAuthorize("hasRole('SYSTEM_ADMIN')")
    @Operation(summary = "[SYSTEM_ADMIN] Cập nhật phác đồ '4 đúng' (tự tăng version & ghi Audit Log)")
    public ApiResponse<ProtocolResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody UpdateProtocolRequest request) {
        return ApiResponse.ok("Cập nhật phác đồ thành công",
                protocolService.update(id, request, SecurityUtils.currentUser()));
    }

    @PatchMapping("/protocols/{id}/deactivate")
    @PreAuthorize("hasRole('SYSTEM_ADMIN')")
    @Operation(summary = "[SYSTEM_ADMIN] Vô hiệu hóa phác đồ (ghi Audit Log)")
    public ApiResponse<ProtocolResponse> deactivate(
            @PathVariable Long id,
            @Valid @RequestBody DeactivateProtocolRequest request) {
        return ApiResponse.ok("Vô hiệu hóa phác đồ thành công",
                protocolService.deactivate(id, request, SecurityUtils.currentUser()));
    }

    @GetMapping("/protocols/{id}/audit-logs")
    @PreAuthorize("hasAnyRole('SYSTEM_ADMIN', 'COOP_ADMIN')")
    @Operation(summary = "[SYSTEM_ADMIN / COOP_ADMIN] Lịch sử thay đổi (Audit Log) của phác đồ")
    public ApiResponse<List<ProtocolAuditLogResponse>> auditLogs(@PathVariable Long id) {
        return ApiResponse.ok(protocolService.getAuditLogs(id));
    }
}
