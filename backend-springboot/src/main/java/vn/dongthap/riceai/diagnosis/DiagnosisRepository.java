package vn.dongthap.riceai.diagnosis;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface DiagnosisRepository extends JpaRepository<Diagnosis, Long> {

    Optional<Diagnosis> findByJobId(String jobId);

    @Query("""
            SELECT d FROM Diagnosis d
            WHERE (:cooperativeId IS NULL OR d.cooperativeId = :cooperativeId)
              AND (:submittedBy IS NULL OR d.submittedBy = :submittedBy)
              AND (:fieldId IS NULL OR d.fieldId = :fieldId)
              AND (:status IS NULL OR d.status = :status)
              AND (:alertLevel IS NULL OR d.alertLevel = :alertLevel)
              AND (:reviewStatus IS NULL OR d.reviewStatus = :reviewStatus)
            ORDER BY d.createdAt DESC, d.id DESC
            """)
    Page<Diagnosis> search(
            @Param("cooperativeId") Long cooperativeId,
            @Param("submittedBy") Long submittedBy,
            @Param("fieldId") Long fieldId,
            @Param("status") DiagnosisStatus status,
            @Param("alertLevel") AlertLevel alertLevel,
            @Param("reviewStatus") ReviewStatus reviewStatus,
            Pageable pageable);

    interface OutbreakRowProjection {
        Long getDiagnosisId();
        Long getFieldId();
        Long getCooperativeId();
        Byte getDiseaseClassId();
        String getDiseaseCode();
        String getDiseaseNameVi();
        String getSeverityLevel();
        String getAlertLevel();
        String getReviewStatus();
        BigDecimal getLatitude();
        BigDecimal getLongitude();
        Double getDistanceMeters();
        Instant getCreatedAt();
    }

    @Query(value = """
            SELECT d.id AS diagnosisId,
                   d.field_id AS fieldId,
                   d.cooperative_id AS cooperativeId,
                   d.predicted_class_id AS diseaseClassId,
                   dc.code AS diseaseCode,
                   dc.name_vi AS diseaseNameVi,
                   d.severity_level AS severityLevel,
                   d.alert_level AS alertLevel,
                   d.review_status AS reviewStatus,
                   f.latitude AS latitude,
                   f.longitude AS longitude,
                   ST_Distance_Sphere(f.location, ST_GeomFromText(CONCAT('POINT(', :targetLat, ' ', :targetLng, ')'), 4326)) AS distanceMeters,
                   d.created_at AS createdAt
            FROM diagnoses d
            JOIN fields f ON d.field_id = f.id
            JOIN disease_classes dc ON d.predicted_class_id = dc.id
            WHERE d.status = 'COMPLETED'
              AND d.predicted_class_id IS NOT NULL
              AND d.predicted_class_id <> 0
              AND (d.severity_level IS NULL OR d.severity_level <> 'NONE')
              AND d.created_at >= :since
              AND (d.calibrated_confidence >= :minConfidence OR d.review_status IN ('CONFIRMED', 'CORRECTED'))
              AND ST_Distance_Sphere(f.location, ST_GeomFromText(CONCAT('POINT(', :targetLat, ' ', :targetLng, ')'), 4326)) <= :radiusMeters
            ORDER BY distanceMeters ASC, d.created_at DESC
            """, nativeQuery = true)
    List<OutbreakRowProjection> findNearbyOutbreaks(
            @Param("targetLat") double targetLat,
            @Param("targetLng") double targetLng,
            @Param("radiusMeters") double radiusMeters,
            @Param("since") Instant since,
            @Param("minConfidence") BigDecimal minConfidence);

    @Query(value = """
            SELECT d.id AS diagnosisId,
                   d.field_id AS fieldId,
                   d.cooperative_id AS cooperativeId,
                   d.predicted_class_id AS diseaseClassId,
                   dc.code AS diseaseCode,
                   dc.name_vi AS diseaseNameVi,
                   d.severity_level AS severityLevel,
                   d.alert_level AS alertLevel,
                   d.review_status AS reviewStatus,
                   f.latitude AS latitude,
                   f.longitude AS longitude,
                   0.0 AS distanceMeters,
                   d.created_at AS createdAt
            FROM diagnoses d
            JOIN fields f ON d.field_id = f.id
            JOIN disease_classes dc ON d.predicted_class_id = dc.id
            WHERE d.status = 'COMPLETED'
              AND d.predicted_class_id IS NOT NULL
              AND d.predicted_class_id <> 0
              AND (d.severity_level IS NULL OR d.severity_level <> 'NONE')
              AND d.created_at >= :since
              AND (d.calibrated_confidence >= :minConfidence OR d.review_status IN ('CONFIRMED', 'CORRECTED'))
              AND (:cooperativeId IS NULL OR d.cooperative_id = :cooperativeId)
              AND (:diseaseClassId IS NULL OR d.predicted_class_id = :diseaseClassId)
            ORDER BY d.created_at DESC
            """, nativeQuery = true)
    List<OutbreakRowProjection> findHeatmapPoints(
            @Param("cooperativeId") Long cooperativeId,
            @Param("diseaseClassId") Byte diseaseClassId,
            @Param("since") Instant since,
            @Param("minConfidence") BigDecimal minConfidence);
}
