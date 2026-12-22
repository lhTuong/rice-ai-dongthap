package vn.dongthap.riceai.outbreak;

import lombok.Builder;
import vn.dongthap.riceai.diagnosis.AlertLevel;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class OutbreakDtos {

    private OutbreakDtos() {
    }

    @Builder
    public record NearbyOutbreakItem(
            Byte diseaseClassId,
            String diseaseCode,
            String diseaseNameVi,
            String severityLevel,
            String alertLevel,
            double distanceMeters,
            BigDecimal approxLatitude,
            BigDecimal approxLongitude,
            boolean sameCooperative,
            boolean verifiedByAgronomist,
            Instant detectedAt
    ) {}

    @Builder
    public record DiseaseOutbreakCount(
            Byte diseaseClassId,
            String diseaseCode,
            String diseaseNameVi,
            long caseCount,
            double nearestDistanceMeters
    ) {}

    @Builder
    public record NearbyOutbreakResponse(
            Long fieldId,
            double radiusKm,
            int days,
            int totalCases,
            AlertLevel areaRiskLevel,
            String advisoryMessage,
            List<DiseaseOutbreakCount> byDisease,
            List<NearbyOutbreakItem> cases
    ) {}

    @Builder
    public record HeatmapPoint(
            Long diagnosisId,
            Long cooperativeId,
            Byte diseaseClassId,
            String diseaseCode,
            String diseaseNameVi,
            String severityLevel,
            String alertLevel,
            BigDecimal latitude,
            BigDecimal longitude,
            Instant detectedAt
    ) {}
}
