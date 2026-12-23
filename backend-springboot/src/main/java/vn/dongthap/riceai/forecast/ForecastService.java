package vn.dongthap.riceai.forecast;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.dongthap.riceai.common.BusinessException;
import vn.dongthap.riceai.common.ErrorCode;
import vn.dongthap.riceai.diagnosis.AlertLevel;
import vn.dongthap.riceai.field.CropStatus;
import vn.dongthap.riceai.field.Field;
import vn.dongthap.riceai.field.FieldCrop;
import vn.dongthap.riceai.field.FieldCropRepository;
import vn.dongthap.riceai.field.FieldService;
import vn.dongthap.riceai.forecast.ForecastDtos.*;
import vn.dongthap.riceai.outbreak.OutbreakService;
import vn.dongthap.riceai.protocol.DiseaseClass;
import vn.dongthap.riceai.protocol.DiseaseClassRepository;
import vn.dongthap.riceai.security.CustomUserDetails;
import vn.dongthap.riceai.security.SecurityUtils;
import vn.dongthap.riceai.weather.WeatherDtos.FieldWeatherResponse;
import vn.dongthap.riceai.weather.WeatherDtos.Weather7dSummary;
import vn.dongthap.riceai.weather.WeatherSyncService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ForecastService {

    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final OutbreakForecastRepository forecastRepository;
    private final FieldService fieldService;
    private final FieldCropRepository fieldCropRepository;
    private final WeatherSyncService weatherSyncService;
    private final OutbreakService outbreakService;
    private final DiseaseClassRepository diseaseClassRepository;
    private final AiForecastClient aiForecastClient;

    @Transactional
    public FieldForecastGenerateResponse generateForField(
            Long fieldId,
            int horizonDays,
            CustomUserDetails currentUser) {
        int safeHorizon = Math.min(Math.max(horizonDays, 1), 7);
        Field field = fieldService.findAndAuthorize(fieldId, currentUser);
        LocalDate today = LocalDate.now(VN_ZONE);

        Optional<FieldCrop> activeCrop = fieldCropRepository
                .findFirstByFieldIdAndStatusOrderBySowingDateDesc(fieldId, CropStatus.ACTIVE);
        Long fieldCropId = activeCrop.map(FieldCrop::getId).orElse(null);
        int nssDays = activeCrop
                .map(c -> (int) Math.max(0L, ChronoUnit.DAYS.between(c.getSowingDate(), today)))
                .orElse(0);

        FieldWeatherResponse weatherRes = weatherSyncService.getFieldWeather(fieldId, 7, currentUser);
        boolean usedDefaultWeather = weatherRes.dailyLogs() == null || weatherRes.dailyLogs().isEmpty();
        Weather7dSummary w = weatherRes.weather7d();

        AiWeather7dPayload weatherPayload = AiWeather7dPayload.builder()
                .tempMinAvgC(toDouble(w != null ? w.tempMinAvgC() : null, 24.0))
                .tempMaxAvgC(toDouble(w != null ? w.tempMaxAvgC() : null, 31.5))
                .humidityMeanPct(toDouble(w != null ? w.humidityMeanPct() : null, 80.0))
                .daysHumidityGt90(w != null ? w.daysHumidityGt90() : 0)
                .dewPointAvgC(toDouble(w != null ? w.dewPointAvgC() : null, 23.0))
                .rainfallSumMm(toDouble(w != null ? w.rainfallSumMm() : null, 0.0))
                .solarRadiationAvgMj(toDouble(w != null ? w.solarRadiationAvgMj() : null, 17.5))
                .build();

        int nearbyCount = outbreakService.getNearbyOutbreaks(fieldId, 5.0, 14, currentUser).totalCases();

        AiForecastResponse aiRes = aiForecastClient.predict(AiForecastRequest.builder()
                .fieldId(field.getId())
                .fieldCropId(fieldCropId)
                .cooperativeId(field.getCooperativeId())
                .forecastDate(today.toString())
                .horizonDays(safeHorizon)
                .nssDays(nssDays)
                .nearbyOutbreaksCount(nearbyCount)
                .weather7d(weatherPayload)
                .build());

        List<ForecastItemResponse> savedItems = new ArrayList<>();
        if (aiRes.topRiskDiseases() != null) {
            for (AiDiseaseRiskItem risk : aiRes.topRiskDiseases()) {
                DiseaseClass dc = diseaseClassRepository.findByCode(risk.diseaseClassCode())
                        .orElse(null);
                if (dc == null) {
                    continue;
                }
                AlertLevel lvl = parseAlert(risk.riskLevel());
                OutbreakForecast entity = OutbreakForecast.builder()
                        .fieldId(field.getId())
                        .fieldCropId(fieldCropId)
                        .cooperativeId(field.getCooperativeId())
                        .diseaseClassId(dc.getId())
                        .forecastDate(today)
                        .horizonDays((byte) safeHorizon)
                        .nssDays(nssDays)
                        .nearbyOutbreaksCount(nearbyCount)
                        .riskScore(risk.riskScore())
                        .riskLevel(lvl)
                        .advisoryText(risk.advisoryText())
                        .modelVersion(aiRes.modelVersion())
                        .build();
                savedItems.add(toItem(forecastRepository.save(entity), dc));
            }
        }

        return FieldForecastGenerateResponse.builder()
                .fieldId(field.getId())
                .forecastDate(today)
                .horizonDays(safeHorizon)
                .nssDays(nssDays)
                .nearbyOutbreaksCount(nearbyCount)
                .overallRiskScore(aiRes.riskScore())
                .overallRiskLevel(parseAlert(aiRes.riskLevel()))
                .modelVersion(aiRes.modelVersion())
                .usedDefaultWeather(usedDefaultWeather)
                .items(savedItems)
                .build();
    }

    @Transactional(readOnly = true)
    public List<ForecastItemResponse> listByField(Long fieldId, CustomUserDetails currentUser) {
        fieldService.findAndAuthorize(fieldId, currentUser);
        Map<Byte, DiseaseClass> diseaseMap = loadDiseaseMap();
        return forecastRepository.findByFieldIdOrderByForecastDateDescRiskScoreDescIdDesc(fieldId).stream()
                .map(f -> toItem(f, diseaseMap.get(f.getDiseaseClassId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public ForecastSummaryResponse getSummary(Long requestedCoopId, int days, CustomUserDetails currentUser) {
        int safeDays = Math.min(Math.max(days, 1), 30);
        LocalDate fromDate = LocalDate.now(VN_ZONE).minusDays(safeDays - 1L);
        Long coopFilter;
        if (SecurityUtils.isCoopAdmin(currentUser)) {
            if (requestedCoopId != null && !requestedCoopId.equals(currentUser.getCooperativeId())) {
                throw new BusinessException(ErrorCode.TENANT_ACCESS_DENIED);
            }
            coopFilter = currentUser.getCooperativeId();
        } else {
            coopFilter = requestedCoopId;
        }

        List<OutbreakForecast> rows = (coopFilter != null)
                ? forecastRepository.findByCooperativeIdAndForecastDateGreaterThanEqualOrderByRiskScoreDesc(coopFilter, fromDate)
                : forecastRepository.findByForecastDateGreaterThanEqualOrderByRiskScoreDesc(fromDate);

        Map<Byte, DiseaseClass> diseaseMap = loadDiseaseMap();
        long red = rows.stream().filter(r -> r.getRiskLevel() == AlertLevel.RED).count();
        long yellow = rows.stream().filter(r -> r.getRiskLevel() == AlertLevel.YELLOW).count();
        long green = rows.stream().filter(r -> r.getRiskLevel() == AlertLevel.GREEN).count();

        List<ForecastItemResponse> top = rows.stream()
                .limit(20)
                .map(f -> toItem(f, diseaseMap.get(f.getDiseaseClassId())))
                .toList();

        return ForecastSummaryResponse.builder()
                .cooperativeId(coopFilter)
                .days(safeDays)
                .totalRecords(rows.size())
                .redCount(red)
                .yellowCount(yellow)
                .greenCount(green)
                .topAlerts(top)
                .build();
    }

    private Map<Byte, DiseaseClass> loadDiseaseMap() {
        return diseaseClassRepository.findAll().stream()
                .collect(Collectors.toMap(DiseaseClass::getId, Function.identity()));
    }

    private ForecastItemResponse toItem(OutbreakForecast f, DiseaseClass dc) {
        return ForecastItemResponse.builder()
                .id(f.getId())
                .fieldId(f.getFieldId())
                .fieldCropId(f.getFieldCropId())
                .cooperativeId(f.getCooperativeId())
                .diseaseClassId(f.getDiseaseClassId())
                .diseaseCode(dc != null ? dc.getCode() : null)
                .diseaseNameVi(dc != null ? dc.getNameVi() : null)
                .forecastDate(f.getForecastDate())
                .horizonDays(f.getHorizonDays())
                .nssDays(f.getNssDays())
                .nearbyOutbreaksCount(f.getNearbyOutbreaksCount())
                .riskScore(f.getRiskScore())
                .riskLevel(f.getRiskLevel())
                .advisoryText(f.getAdvisoryText())
                .modelVersion(f.getModelVersion())
                .createdAt(f.getCreatedAt())
                .build();
    }

    private AlertLevel parseAlert(String raw) {
        if (raw == null) return AlertLevel.GREEN;
        try {
            return AlertLevel.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return AlertLevel.GREEN;
        }
    }

    private double toDouble(BigDecimal val, double fallback) {
        return val != null ? val.doubleValue() : fallback;
    }
}
