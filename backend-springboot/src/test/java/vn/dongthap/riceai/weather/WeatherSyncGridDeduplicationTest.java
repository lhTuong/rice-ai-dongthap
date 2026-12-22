package vn.dongthap.riceai.weather;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import vn.dongthap.riceai.field.Field;
import vn.dongthap.riceai.field.FieldRepository;
import vn.dongthap.riceai.field.FieldService;
import vn.dongthap.riceai.weather.WeatherDtos.DailyWeatherData;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WeatherSyncGridDeduplicationTest {

    @Mock private WeatherLogRepository weatherLogRepository;
    @Mock private FieldRepository fieldRepository;
    @Mock private FieldService fieldService;
    @Mock private OpenMeteoClient openMeteoClient;

    @Test
    void syncFields_deduplicatesOpenMeteoCallsWithinSame1KmGridCell() {
        WeatherSyncService service = new WeatherSyncService(
                weatherLogRepository, fieldRepository, fieldService, openMeteoClient);

        Field f1 = Field.builder().id(1L).cooperativeId(1L)
                .latitude(new BigDecimal("10.2921")).longitude(new BigDecimal("105.6312")).build();
        Field f2 = Field.builder().id(3L).cooperativeId(1L)
                .latitude(new BigDecimal("10.2889")).longitude(new BigDecimal("105.6275")).build();
        Field f3 = Field.builder().id(4L).cooperativeId(1L)
                .latitude(new BigDecimal("10.2940")).longitude(new BigDecimal("105.6260")).build();

        List<DailyWeatherData> mockDaily = List.of(
                DailyWeatherData.builder()
                        .logDate(LocalDate.now()).tempMinC(new BigDecimal("23.0"))
                        .tempMaxC(new BigDecimal("31.0")).tempMeanC(new BigDecimal("27.0"))
                        .humidityMeanPct(new BigDecimal("92.0")).dewPointC(new BigDecimal("24.0"))
                        .rainfallMm(new BigDecimal("5.5")).solarRadiationMj(new BigDecimal("17.0")).build(),
                DailyWeatherData.builder()
                        .logDate(LocalDate.now().minusDays(1)).tempMinC(new BigDecimal("24.0"))
                        .tempMaxC(new BigDecimal("32.0")).tempMeanC(new BigDecimal("28.0"))
                        .humidityMeanPct(new BigDecimal("82.0")).dewPointC(new BigDecimal("22.0"))
                        .rainfallMm(new BigDecimal("1.5")).solarRadiationMj(new BigDecimal("19.0")).build()
        );

        when(openMeteoClient.fetchDailyWeather(anyDouble(), anyDouble(), eq(7))).thenReturn(mockDaily);
        when(weatherLogRepository.findByCooperativeIdAndFieldIdAndLogDate(anyLong(), anyLong(), any()))
                .thenReturn(Optional.empty());

        var res = service.syncFieldsInternal(List.of(f1, f2, f3), 7);

        assertThat(res.fieldsSynced()).isEqualTo(3);
        assertThat(res.openMeteoCallsMade()).isEqualTo(1);
        assertThat(res.recordsUpserted()).isEqualTo(6);
        verify(openMeteoClient, times(1)).fetchDailyWeather(anyDouble(), anyDouble(), eq(7));

        var summary = service.computeSummary(mockDaily);
        assertThat(summary.daysHumidityGt90()).isEqualTo(1);
        assertThat(summary.rainfallSumMm()).isEqualByComparingTo("7.00");
        assertThat(summary.tempMinAvgC()).isEqualByComparingTo("23.50");
    }
}
