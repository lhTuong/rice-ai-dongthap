package vn.dongthap.riceai.diagnosis;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.diagnosis")
public class DiagnosisProperties {
    private BigDecimal abstainConfidenceThreshold = new BigDecimal("0.60");
    private BigDecimal highConfidenceThreshold = new BigDecimal("0.85");
}
