package vn.dongthap.riceai.cooperative;

import jakarta.validation.constraints.*;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.Instant;

public final class CooperativeDtos {

    private CooperativeDtos() {
    }

    public record CreateCooperativeRequest(
            @NotBlank @Size(max = 40) String code,
            @NotBlank @Size(max = 180) String name,
            @Size(max = 100) String province,
            @NotBlank @Size(max = 100) String district,
            @NotBlank @Size(max = 100) String commune,
            @NotNull @DecimalMin("-90.0") @DecimalMax("90.0") BigDecimal centerLat,
            @NotNull @DecimalMin("-180.0") @DecimalMax("180.0") BigDecimal centerLng
    ) {}

    public record UpdateCooperativeRequest(
            @NotBlank @Size(max = 180) String name,
            @Size(max = 100) String province,
            @NotBlank @Size(max = 100) String district,
            @NotBlank @Size(max = 100) String commune,
            @NotNull @DecimalMin("-90.0") @DecimalMax("90.0") BigDecimal centerLat,
            @NotNull @DecimalMin("-180.0") @DecimalMax("180.0") BigDecimal centerLng
    ) {}

    public record UpdateStatusRequest(
            @NotNull CooperativeStatus status
    ) {}

    @Builder
    public record CooperativeResponse(
            Long id,
            String code,
            String name,
            String province,
            String district,
            String commune,
            BigDecimal centerLat,
            BigDecimal centerLng,
            CooperativeStatus status,
            Instant createdAt,
            Instant updatedAt
    ) {
        public static CooperativeResponse from(Cooperative c) {
            return CooperativeResponse.builder()
                    .id(c.getId())
                    .code(c.getCode())
                    .name(c.getName())
                    .province(c.getProvince())
                    .district(c.getDistrict())
                    .commune(c.getCommune())
                    .centerLat(c.getCenterLat())
                    .centerLng(c.getCenterLng())
                    .status(c.getStatus())
                    .createdAt(c.getCreatedAt())
                    .updatedAt(c.getUpdatedAt())
                    .build();
        }
    }
}
