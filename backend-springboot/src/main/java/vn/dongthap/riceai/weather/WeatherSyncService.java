package vn.dongthap.riceai.weather;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.dongthap.riceai.field.Field;
import vn.dongthap.riceai.field.FieldRepository;
import vn.dongthap.riceai.field.FieldService;
import vn.dongthap.riceai.security.CustomUserDetails;
import vn.dongthap.riceai.security.SecurityUtils;
import vn.dongthap.riceai.weather.WeatherDtos.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class WeatherSyncService {

    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final WeatherLogRepository weatherLogRepository;
    private final FieldRepository fieldRepository;
    private final FieldService fieldService;
    private final OpenMeteoClient openMeteoClient;

    @Value("${app.weather.past-days:7}")
    private int defaultPastDays;

    @Scheduled(cron = "${app.weather.sync-cron:0 30 5 * * *}", zone = "Asia/Ho_Chi_Minh")
    public void scheduledDailySync() {
        log.info("Bắt đầu đồng bộ thời tiết Open-Meteo tự động hằng sáng (05:30 VN)...");
        WeatherSyncResponse res = syncFieldsInternal(fieldRepository.findAll(), defaultPastDays);
        log.info("Hoàn tất đồng bộ thời tiết: fields={}, apiCalls={}, upserted={}",
                res.fieldsSynced(), res.openMeteoCallsMade(), res.recordsUpserted());
    }

    @Transactional
    public WeatherSyncResponse syncWeather(Long fieldId, Integer pastDays, CustomUserDetails currentUser) {
        int days = (pastDays != null && pastDays >= 1) ? Math.min(pastDays, 30) : defaultPastDays;
        List<Field> targetFields;
        if (fieldId != null) {
            targetFields = List.of(fieldService.findAndAuthorize(fieldId, currentUser));
        } else if (SecurityUtils.isCoopAdmin(currentUser)) {
            targetFields = fieldRepository.search(
                    currentUser.getCooperativeId(), null, null, Pageable.unpaged()).getContent();
        } else {
            targetFields = fieldRepository.findAll();
        }
        return syncFieldsInternal(targetFields, days);
    }

    /**
     * Gom nhóm các thửa ruộng theo ô lưới ~1 km (round lat/lng 2 chữ số thập phân)
     * để chỉ gọi Open-Meteo 1 lần/ô lưới rồi phân phối bản ghi riêng cho từng thửa ruộng.
     */
    @Transactional
    public WeatherSyncResponse syncFieldsInternal(List<Field> targetFields, int pastDays) {
        if (targetFields == null || targetFields.isEmpty()) {
            return WeatherSyncResponse.builder()
                    .fieldsSynced(0).openMeteoCallsMade(0).recordsUpserted(0).syncedAt(Instant.now()).build();
        }

        Map<String, List<Field>> gridBuckets = new LinkedHashMap<>();
        for (Field f : targetFields) {
            String key = toGridKey(f.getLatitude(), f.getLongitude());
            gridBuckets.computeIfAbsent(key, k -> new ArrayList<>()).add(f);
        }

        int apiCalls = 0;
        int upserted = 0;
        for (List<Field> bucket : gridBuckets.values()) {
            Field rep = bucket.get(0);
            double gridLat = rep.getLatitude().setScale(2, RoundingMode.HALF_UP).doubleValue();
            double gridLng = rep.getLongitude().setScale(2, RoundingMode.HALF_UP).doubleValue();
            List<DailyWeatherData> dailyList = openMeteoClient.fetchDailyWeather(gridLat, gridLng, pastDays);
            apiCalls++;

            for (Field field : bucket) {
                for (DailyWeatherData d : dailyList) {
                    WeatherLog logRow = weatherLogRepository
                            .findByCooperativeIdAndFieldIdAndLogDate(
                                    field.getCooperativeId(), field.getId(), d.logDate())
                            .orElseGet(() -> WeatherLog.builder()
                                    .cooperativeId(field.getCooperativeId())
                                    .fieldId(field.getId())
                                    .logDate(d.logDate())
                                    .source("OPEN_METEO")
                                    .build());
                    logRow.setTempMinC(d.tempMinC());
                    logRow.setTempMaxC(d.tempMaxC());
                    logRow.setTempMeanC(d.tempMeanC());
                    logRow.setHumidityMeanPct(d.humidityMeanPct());
                    logRow.setDewPointC(d.dewPointC());
                    logRow.setRainfallMm(d.rainfallMm());
                    logRow.setSolarRadiationMj(d.solarRadiationMj());
                    logRow.setSource("OPEN_METEO");
                    weatherLogRepository.save(logRow);
                    upserted++;
                }
            }
        }

        return WeatherSyncResponse.builder()
                .fieldsSynced(targetFields.size())
                .openMeteoCallsMade(apiCalls)
                .recordsUpserted(upserted)
                .syncedAt(Instant.now())
                .build();
    }

    @Transactional(readOnly = true)
    public FieldWeatherResponse getFieldWeather(Long fieldId, int days, CustomUserDetails currentUser) {
        fieldService.findAndAuthorize(fieldId, currentUser);
        int safeDays = Math.min(Math.max(days, 1), 30);
        LocalDate fromDate = LocalDate.now(VN_ZONE).minusDays(safeDays);
        List<WeatherLog> logs = weatherLogRepository
                .findByFieldIdAndLogDateGreaterThanEqualOrderByLogDateDesc(fieldId, fromDate);

        List<DailyWeatherData> daily = logs.stream()
                .map(l -> DailyWeatherData.builder()
                        .logDate(l.getLogDate())
                        .tempMinC(l.getTempMinC())
                        .tempMaxC(l.getTempMaxC())
                        .tempMeanC(l.getTempMeanC())
                        .humidityMeanPct(l.getHumidityMeanPct())
                        .dewPointC(l.getDewPointC())
                        .rainfallMm(l.getRainfallMm())
                        .solarRadiationMj(l.getSolarRadiationMj())
                        .build())
                .toList();

        return FieldWeatherResponse.builder()
                .fieldId(fieldId)
                .daysRequested(safeDays)
                .weather7d(computeSummary(daily))
                .dailyLogs(daily)
                .build();
    }

    public Weather7dSummary computeSummary(List<DailyWeatherData> rows) {
        if (rows == null || rows.isEmpty()) {
            return Weather7dSummary.builder()
                    .daysHumidityGt90(0)
                    .rainfallSumMm(BigDecimal.ZERO)
                    .build();
        }
        List<DailyWeatherData> window = rows.size() > 7 ? rows.subList(0, 7) : rows;
        BigDecimal threshold90 = new BigDecimal("90");
        int daysGt90 = (int) window.stream()
                .filter(d -> d.humidityMeanPct() != null && d.humidityMeanPct().compareTo(threshold90) > 0)
                .count();

        BigDecimal rainSum = window.stream()
                .map(DailyWeatherData::rainfallMm)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        return Weather7dSummary.builder()
                .tempMinAvgC(avg(window.stream().map(DailyWeatherData::tempMinC).toList()))
                .tempMaxAvgC(avg(window.stream().map(DailyWeatherData::tempMaxC).toList()))
                .humidityMeanPct(avg(window.stream().map(DailyWeatherData::humidityMeanPct).toList()))
                .daysHumidityGt90(daysGt90)
                .dewPointAvgC(avg(window.stream().map(DailyWeatherData::dewPointC).toList()))
                .rainfallSumMm(rainSum)
                .solarRadiationAvgMj(avg(window.stream().map(DailyWeatherData::solarRadiationMj).toList()))
                .build();
    }

    private BigDecimal avg(List<BigDecimal> values) {
        List<BigDecimal> valid = values.stream().filter(Objects::nonNull).toList();
        if (valid.isEmpty()) {
            return null;
        }
        BigDecimal sum = valid.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return sum.divide(BigDecimal.valueOf(valid.size()), 2, RoundingMode.HALF_UP);
    }

    private String toGridKey(BigDecimal lat, BigDecimal lng) {
        return lat.setScale(2, RoundingMode.HALF_UP) + "," + lng.setScale(2, RoundingMode.HALF_UP);
    }
}
