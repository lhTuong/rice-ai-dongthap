package vn.dongthap.riceai.field;

import jakarta.validation.constraints.*;
import lombok.Builder;
import vn.dongthap.riceai.cooperative.Cooperative;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

public final class FieldDtos {

    private FieldDtos() {
    }

    public record CreateFieldRequest(
            @Size(max = 40) String code,
            @NotBlank(message = "Tên thửa ruộng không được để trống") @Size(max = 150) String name,
            @NotNull(message = "Phải chọn chế độ tạo thửa ruộng") FieldCreationMode creationMode,
            Long cooperativeId,
            @Pattern(regexp = "^0\\d{9,10}$", message = "Số điện thoại chủ ruộng không hợp lệ") String ownerPhone,
            @DecimalMin(value = "0.001", message = "Diện tích phải lớn hơn 0") BigDecimal areaHa,
            @DecimalMin("-90.0") @DecimalMax("90.0") BigDecimal latitude,
            @DecimalMin("-180.0") @DecimalMax("180.0") BigDecimal longitude,
            @Size(max = 255) String addressNote
    ) {}

    public record UpdateFieldRequest(
            @NotBlank @Size(max = 150) String name,
            @DecimalMin(value = "0.001") BigDecimal areaHa,
            @DecimalMin("-90.0") @DecimalMax("90.0") BigDecimal latitude,
            @DecimalMin("-180.0") @DecimalMax("180.0") BigDecimal longitude,
            @Size(max = 255) String addressNote
    ) {}

    @Builder
    public record FieldResponse(
            Long id,
            String code,
            String name,
            Long cooperativeId,
            String cooperativeName,
            String district,
            Long farmerId,
            String ownerPhone,
            BigDecimal areaHa,
            BigDecimal latitude,
            BigDecimal longitude,
            FieldCreationMode creationMode,
            String addressNote,
            boolean claimed,
            Instant createdAt,
            Instant updatedAt
    ) {
        public static FieldResponse from(Field f, Cooperative coop) {
            return FieldResponse.builder()
                    .id(f.getId())
                    .code(f.getCode())
                    .name(f.getName())
                    .cooperativeId(f.getCooperativeId())
                    .cooperativeName(coop != null ? coop.getName() : null)
                    .district(coop != null ? coop.getDistrict() : null)
                    .farmerId(f.getFarmerId())
                    .ownerPhone(f.getOwnerPhone())
                    .areaHa(f.getAreaHa())
                    .latitude(f.getLatitude())
                    .longitude(f.getLongitude())
                    .creationMode(f.getCreationMode())
                    .addressNote(f.getAddressNote())
                    .claimed(f.getFarmerId() != null)
                    .createdAt(f.getCreatedAt())
                    .updatedAt(f.getUpdatedAt())
                    .build();
        }
    }

    public record CreateCropRequest(
            @NotBlank @Size(max = 30) String seasonCode,
            @NotBlank @Size(max = 100) String seasonName,
            @Size(max = 80) String riceVariety,
            @NotNull(message = "Ngày sạ không được để trống") LocalDate sowingDate,
            LocalDate expectedHarvestDate
    ) {}

    public record HarvestCropRequest(
            LocalDate actualHarvestDate
    ) {}

    @Builder
    public record FieldCropResponse(
            Long id,
            Long fieldId,
            String seasonCode,
            String seasonName,
            String riceVariety,
            LocalDate sowingDate,
            LocalDate expectedHarvestDate,
            LocalDate actualHarvestDate,
            CropStatus status,
            long nssDays,
            Instant createdAt
    ) {
        public static FieldCropResponse from(FieldCrop c) {
            LocalDate endDate = (c.getStatus() == CropStatus.HARVESTED && c.getActualHarvestDate() != null)
                    ? c.getActualHarvestDate()
                    : LocalDate.now();
            long nss = Math.max(0L, ChronoUnit.DAYS.between(c.getSowingDate(), endDate));
            return FieldCropResponse.builder()
                    .id(c.getId())
                    .fieldId(c.getFieldId())
                    .seasonCode(c.getSeasonCode())
                    .seasonName(c.getSeasonName())
                    .riceVariety(c.getRiceVariety())
                    .sowingDate(c.getSowingDate())
                    .expectedHarvestDate(c.getExpectedHarvestDate())
                    .actualHarvestDate(c.getActualHarvestDate())
                    .status(c.getStatus())
                    .nssDays(nss)
                    .createdAt(c.getCreatedAt())
                    .build();
        }
    }
}
