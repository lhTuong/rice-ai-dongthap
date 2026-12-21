package vn.dongthap.riceai.cooperative;

import lombok.Builder;

@Builder
public record CooperativeSummaryDto(
        Long id,
        String code,
        String name,
        String district,
        String commune
) {
    public static CooperativeSummaryDto from(Cooperative c) {
        return CooperativeSummaryDto.builder()
                .id(c.getId())
                .code(c.getCode())
                .name(c.getName())
                .district(c.getDistrict())
                .commune(c.getCommune())
                .build();
    }
}
