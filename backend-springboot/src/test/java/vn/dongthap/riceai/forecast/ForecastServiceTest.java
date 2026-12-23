package vn.dongthap.riceai.forecast;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import vn.dongthap.riceai.common.BusinessException;
import vn.dongthap.riceai.common.ErrorCode;
import vn.dongthap.riceai.diagnosis.AlertLevel;
import vn.dongthap.riceai.field.CropStatus;
import vn.dongthap.riceai.field.Field;
import vn.dongthap.riceai.field.FieldCrop;
import vn.dongthap.riceai.field.FieldCropRepository;
import vn.dongthap.riceai.field.FieldService;
import vn.dongthap.riceai.forecast.ForecastDtos.AiDiseaseRiskItem;
import vn.dongthap.riceai.forecast.ForecastDtos.AiForecastResponse;
import vn.dongthap.riceai.outbreak.OutbreakDtos.NearbyOutbreakResponse;
import vn.dongthap.riceai.outbreak.OutbreakService;
import vn.dongthap.riceai.protocol.DiseaseClass;
import vn.dongthap.riceai.protocol.DiseaseClassRepository;
import vn.dongthap.riceai.security.CustomUserDetails;
import vn.dongthap.riceai.user.Role;
import vn.dongthap.riceai.user.User;
import vn.dongthap.riceai.weather.WeatherDtos.FieldWeatherResponse;
import vn.dongthap.riceai.weather.WeatherDtos.Weather7dSummary;
import vn.dongthap.riceai.weather.WeatherSyncService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ForecastServiceTest {

    @Mock private OutbreakForecastRepository forecastRepository;
    @Mock private FieldService fieldService;
    @Mock private FieldCropRepository fieldCropRepository;
    @Mock private WeatherSyncService weatherSyncService;
    @Mock private OutbreakService outbreakService;
    @Mock private DiseaseClassRepository diseaseClassRepository;
    @Mock private AiForecastClient aiForecastClient;

    @InjectMocks private ForecastService forecastService;

    private final CustomUserDetails farmer = new CustomUserDetails(User.builder()
            .id(4L).phone("0911111111").role(Role.FARMER).isActive(true).build());

    private final CustomUserDetails coopAdminLV = new CustomUserDetails(User.builder()
            .id(2L).phone("0901000001").role(Role.COOP_ADMIN).cooperativeId(1L).isActive(true).build());

    @Test
    void generateForField_callsFastApiAndPersistsOutbreakForecasts() {
        Field field = Field.builder().id(1L).cooperativeId(1L).farmerId(4L).build();
        FieldCrop crop = FieldCrop.builder().id(1L).fieldId(1L)
                .sowingDate(LocalDate.now().minusDays(30)).status(CropStatus.ACTIVE).build();
        Weather7dSummary summary = Weather7dSummary.builder()
                .tempMinAvgC(new BigDecimal("23.0")).tempMaxAvgC(new BigDecimal("31.0"))
                .humidityMeanPct(new BigDecimal("86.0")).daysHumidityGt90(2)
                .dewPointAvgC(new BigDecimal("24.0")).rainfallSumMm(new BigDecimal("12.0"))
                .solarRadiationAvgMj(new BigDecimal("17.0")).build();
        DiseaseClass blast = DiseaseClass.builder().id((byte) 1).code("Blast").nameVi("Bệnh đạo ôn").build();

        when(fieldService.findAndAuthorize(1L, farmer)).thenReturn(field);
        when(fieldCropRepository.findFirstByFieldIdAndStatusOrderBySowingDateDesc(1L, CropStatus.ACTIVE))
                .thenReturn(Optional.of(crop));
        when(weatherSyncService.getFieldWeather(1L, 7, farmer))
                .thenReturn(FieldWeatherResponse.builder().fieldId(1L).daysRequested(7).weather7d(summary).dailyLogs(List.of()).build());
        when(outbreakService.getNearbyOutbreaks(1L, 5.0, 14, farmer))
                .thenReturn(NearbyOutbreakResponse.builder().fieldId(1L).totalCases(2).areaRiskLevel(AlertLevel.YELLOW).build());
        when(aiForecastClient.predict(any())).thenReturn(new AiForecastResponse(
                1L, LocalDate.now().toString(), 5, "forecast-stub-v0.1",
                new BigDecimal("0.7200"), "YELLOW",
                List.of(new AiDiseaseRiskItem("Blast", "Bệnh đạo ôn",
                        new BigDecimal("0.7200"), "YELLOW", "Theo dõi vết chấm kim"))));
        when(diseaseClassRepository.findByCode("Blast")).thenReturn(Optional.of(blast));
        when(forecastRepository.save(any(OutbreakForecast.class))).thenAnswer(inv -> {
            OutbreakForecast f = inv.getArgument(0);
            f.setId(77L);
            return f;
        });

        var res = forecastService.generateForField(1L, 5, farmer);
        assertThat(res.overallRiskLevel()).isEqualTo(AlertLevel.YELLOW);
        assertThat(res.usedDefaultWeather()).isTrue();
        assertThat(res.items()).hasSize(1);
        assertThat(res.items().get(0).diseaseCode()).isEqualTo("Blast");
    }

    @Test
    void getSummary_coopAdminCannotQueryAnotherCooperative() {
        assertThatThrownBy(() -> forecastService.getSummary(2L, 7, coopAdminLV))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.TENANT_ACCESS_DENIED);
    }
}
