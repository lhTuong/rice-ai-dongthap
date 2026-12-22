package vn.dongthap.riceai.outbreak;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import vn.dongthap.riceai.diagnosis.AlertLevel;
import vn.dongthap.riceai.diagnosis.DiagnosisProperties;
import vn.dongthap.riceai.diagnosis.DiagnosisRepository;
import vn.dongthap.riceai.diagnosis.DiagnosisRepository.OutbreakRowProjection;
import vn.dongthap.riceai.field.Field;
import vn.dongthap.riceai.field.FieldService;
import vn.dongthap.riceai.security.CustomUserDetails;
import vn.dongthap.riceai.user.Role;
import vn.dongthap.riceai.user.User;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OutbreakSpatialAnonymizationTest {

    @Mock private DiagnosisRepository diagnosisRepository;
    @Mock private FieldService fieldService;

    @Test
    void getNearbyOutbreaks_crossCoopAnonymizesCoordinatesAndComputesRedRisk() {
        OutbreakService service = new OutbreakService(diagnosisRepository, fieldService, new DiagnosisProperties());
        CustomUserDetails farmer = new CustomUserDetails(User.builder()
                .id(5L).phone("0922222222").role(Role.FARMER).isActive(true).build());
        Field target = Field.builder().id(3L).cooperativeId(1L)
                .latitude(new BigDecimal("10.2889000")).longitude(new BigDecimal("105.6275000")).build();

        OutbreakRowProjection crossCoopRed = new OutbreakRowProjection() {
            public Long getDiagnosisId() { return 101L; }
            public Long getFieldId() { return 2L; }
            public Long getCooperativeId() { return 2L; }
            public Byte getDiseaseClassId() { return 1; }
            public String getDiseaseCode() { return "Blast"; }
            public String getDiseaseNameVi() { return "Bệnh đạo ôn"; }
            public String getSeverityLevel() { return "HEAVY"; }
            public String getAlertLevel() { return "RED"; }
            public String getReviewStatus() { return "CONFIRMED"; }
            public BigDecimal getLatitude() { return new BigDecimal("10.2395678"); }
            public BigDecimal getLongitude() { return new BigDecimal("105.6641234"); }
            public Double getDistanceMeters() { return 1450.7; }
            public Instant getCreatedAt() { return Instant.now(); }
        };

        when(fieldService.findAndAuthorize(3L, farmer)).thenReturn(target);
        when(diagnosisRepository.findNearbyOutbreaks(anyDouble(), anyDouble(), eq(5000.0), any(), eq(new BigDecimal("0.60"))))
                .thenReturn(List.of(crossCoopRed));

        var res = service.getNearbyOutbreaks(3L, 5.0, 14, farmer);

        assertThat(res.totalCases()).isEqualTo(1);
        assertThat(res.areaRiskLevel()).isEqualTo(AlertLevel.RED);
        var item = res.cases().get(0);
        assertThat(item.sameCooperative()).isFalse();
        assertThat(item.verifiedByAgronomist()).isTrue();
        assertThat(item.approxLatitude()).isEqualByComparingTo("10.240");
        assertThat(item.approxLongitude()).isEqualByComparingTo("105.664");
        assertThat(item.distanceMeters()).isEqualTo(1451.0);
    }
}
