package vn.dongthap.riceai.field;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FieldRepository extends JpaRepository<Field, Long> {

    boolean existsByCode(String code);

    @Modifying(clearAutomatically = true)
    @Query("UPDATE Field f SET f.farmerId = :farmerId WHERE f.ownerPhone = :ownerPhone AND f.farmerId IS NULL")
    int claimFieldsByOwnerPhone(@Param("ownerPhone") String ownerPhone, @Param("farmerId") Long farmerId);

    @Query("""
            SELECT f FROM Field f
            WHERE (:cooperativeId IS NULL OR f.cooperativeId = :cooperativeId)
              AND (:farmerId IS NULL OR f.farmerId = :farmerId)
              AND (:search IS NULL OR LOWER(f.name) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(f.code) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR f.ownerPhone LIKE CONCAT('%', :search, '%'))
            ORDER BY f.createdAt DESC
            """)
    Page<Field> search(
            @Param("cooperativeId") Long cooperativeId,
            @Param("farmerId") Long farmerId,
            @Param("search") String search,
            Pageable pageable);
}
