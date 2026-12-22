package vn.dongthap.riceai.weather;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface WeatherLogRepository extends JpaRepository<WeatherLog, Long> {

    Optional<WeatherLog> findByCooperativeIdAndFieldIdAndLogDate(
            Long cooperativeId, Long fieldId, LocalDate logDate);

    List<WeatherLog> findByFieldIdAndLogDateGreaterThanEqualOrderByLogDateDesc(
            Long fieldId, LocalDate fromDate);
}
