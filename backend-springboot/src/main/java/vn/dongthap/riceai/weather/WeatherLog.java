package vn.dongthap.riceai.weather;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "weather_logs")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WeatherLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "cooperative_id", nullable = false)
    private Long cooperativeId;

    @Column(name = "field_id")
    private Long fieldId;

    @Column(name = "log_date", nullable = false)
    private LocalDate logDate;

    @Column(name = "temp_min_c", precision = 5, scale = 2)
    private BigDecimal tempMinC;

    @Column(name = "temp_max_c", precision = 5, scale = 2)
    private BigDecimal tempMaxC;

    @Column(name = "temp_mean_c", precision = 5, scale = 2)
    private BigDecimal tempMeanC;

    @Column(name = "humidity_mean_pct", precision = 5, scale = 2)
    private BigDecimal humidityMeanPct;

    @Column(name = "dew_point_c", precision = 5, scale = 2)
    private BigDecimal dewPointC;

    @Column(name = "rainfall_mm", precision = 6, scale = 2)
    private BigDecimal rainfallMm;

    @Column(name = "solar_radiation_mj", precision = 6, scale = 2)
    private BigDecimal solarRadiationMj;

    @Column(nullable = false, length = 50)
    private String source;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
