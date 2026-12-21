package vn.dongthap.riceai.cooperative;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CooperativeRepository extends JpaRepository<Cooperative, Long> {

    boolean existsByCode(String code);

    @Query("""
            SELECT c FROM Cooperative c
            WHERE (:district IS NULL OR LOWER(c.district) LIKE LOWER(CONCAT('%', :district, '%')))
              AND (:commune IS NULL OR LOWER(c.commune) LIKE LOWER(CONCAT('%', :commune, '%')))
              AND (:status IS NULL OR c.status = :status)
            ORDER BY c.district ASC, c.name ASC
            """)
    List<Cooperative> search(
            @Param("district") String district,
            @Param("commune") String commune,
            @Param("status") CooperativeStatus status);

    @Query("SELECT DISTINCT c FROM Cooperative c JOIN Field f ON f.cooperativeId = c.id WHERE f.farmerId = :farmerId ORDER BY c.name ASC")
    List<Cooperative> findDistinctByFarmerId(@Param("farmerId") Long farmerId);

    @Query(value = """
            SELECT * FROM cooperatives c
            WHERE c.status = 'ACTIVE'
            ORDER BY ST_Distance_Sphere(c.center_location, ST_GeomFromText(CONCAT('POINT(', :lat, ' ', :lng, ')'), 4326)) ASC
            LIMIT 1
            """, nativeQuery = true)
    Optional<Cooperative> findNearestActiveCooperative(@Param("lat") double lat, @Param("lng") double lng);
}
