package vn.dongthap.riceai.protocol;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface TreatmentProtocolRepository extends JpaRepository<TreatmentProtocol, Long> {

    boolean existsByDiseaseClassIdAndSeverityLevel(Byte diseaseClassId, SeverityLevel severityLevel);

    Optional<TreatmentProtocol> findFirstByDiseaseClassIdAndSeverityLevelAndIsActiveTrue(
            Byte diseaseClassId, SeverityLevel severityLevel);

    Optional<TreatmentProtocol> findFirstByDiseaseClassIdAndIsActiveTrueOrderByVersionDescIdAsc(
            Byte diseaseClassId);

    @Query("""
            SELECT p FROM TreatmentProtocol p
            WHERE (:diseaseClassId IS NULL OR p.diseaseClassId = :diseaseClassId)
              AND (:severityLevel IS NULL OR p.severityLevel = :severityLevel)
              AND (:isActive IS NULL OR p.isActive = :isActive)
            ORDER BY p.diseaseClassId ASC, p.severityLevel ASC
            """)
    List<TreatmentProtocol> search(
            @Param("diseaseClassId") Byte diseaseClassId,
            @Param("severityLevel") SeverityLevel severityLevel,
            @Param("isActive") Boolean isActive);
}
