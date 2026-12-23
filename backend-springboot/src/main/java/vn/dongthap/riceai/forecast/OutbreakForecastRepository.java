package vn.dongthap.riceai.forecast;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface OutbreakForecastRepository extends JpaRepository<OutbreakForecast, Long> {
    List<OutbreakForecast> findByFieldIdOrderByForecastDateDescRiskScoreDescIdDesc(Long fieldId);
    List<OutbreakForecast> findByCooperativeIdAndForecastDateGreaterThanEqualOrderByRiskScoreDesc(
            Long cooperativeId, LocalDate fromDate);
    List<OutbreakForecast> findByForecastDateGreaterThanEqualOrderByRiskScoreDesc(LocalDate fromDate);
}
