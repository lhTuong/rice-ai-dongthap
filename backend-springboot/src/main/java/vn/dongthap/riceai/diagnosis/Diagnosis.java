package vn.dongthap.riceai.diagnosis;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import vn.dongthap.riceai.protocol.SeverityLevel;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "diagnoses")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Diagnosis {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "job_id", nullable = false, unique = true, length = 36)
    private String jobId;

    @Column(name = "field_id", nullable = false)
    private Long fieldId;

    @Column(name = "field_crop_id")
    private Long fieldCropId;

    @Column(name = "cooperative_id", nullable = false)
    private Long cooperativeId;

    @Column(name = "submitted_by", nullable = false)
    private Long submittedBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_mode", nullable = false, length = 20)
    private SourceMode sourceMode;

    @Column(name = "image_key", nullable = false, length = 255)
    private String imageKey;

    @Column(name = "gradcam_key", length = 255)
    private String gradcamKey;

    @Column(name = "gatekeeper_passed")
    private Boolean gatekeeperPassed;

    @Column(name = "predicted_class_id")
    private Byte predictedClassId;

    @Column(name = "raw_confidence", precision = 5, scale = 4)
    private BigDecimal rawConfidence;

    @Column(name = "calibrated_confidence", precision = 5, scale = 4)
    private BigDecimal calibratedConfidence;

    @Column(name = "lesion_percent", precision = 5, scale = 2)
    private BigDecimal lesionPercent;

    @Enumerated(EnumType.STRING)
    @Column(name = "severity_level", length = 20)
    private SeverityLevel severityLevel;

    @Enumerated(EnumType.STRING)
    @Column(name = "alert_level", length = 20)
    private AlertLevel alertLevel;

    @Column(name = "protocol_id")
    private Long protocolId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DiagnosisStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "review_status", nullable = false, length = 20)
    private ReviewStatus reviewStatus;

    @Column(name = "reviewed_by")
    private Long reviewedBy;

    @Column(name = "review_note", length = 500)
    private String reviewNote;

    @Column(name = "model_version", length = 64)
    private String modelVersion;

    @Column(name = "latency_ms")
    private Integer latencyMs;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
