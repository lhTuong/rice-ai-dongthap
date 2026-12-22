package vn.dongthap.riceai.user;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByPhone(String phone);

    boolean existsByPhone(String phone);

    boolean existsByEmail(String email);

    @Query("""
            SELECT u FROM User u
            WHERE (:role IS NULL OR u.role = :role)
              AND (:cooperativeId IS NULL OR u.cooperativeId = :cooperativeId)
              AND (:search IS NULL OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR u.phone LIKE CONCAT('%', :search, '%'))
            ORDER BY u.createdAt DESC
            """)
    Page<User> searchUsers(
            @Param("role") Role role,
            @Param("cooperativeId") Long cooperativeId,
            @Param("search") String search,
            Pageable pageable);

    @Query(value = """
            SELECT DISTINCT u FROM User u
            JOIN Field f ON f.farmerId = u.id
            WHERE f.cooperativeId = :coopId
              AND u.role = 'FARMER'
              AND (:search IS NULL OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR u.phone LIKE CONCAT('%', :search, '%'))
            ORDER BY u.fullName ASC
            """,
            countQuery = """
            SELECT COUNT(DISTINCT u.id) FROM User u
            JOIN Field f ON f.farmerId = u.id
            WHERE f.cooperativeId = :coopId
              AND u.role = 'FARMER'
              AND (:search IS NULL OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR u.phone LIKE CONCAT('%', :search, '%'))
            """)
    Page<User> findFarmersByCooperativeId(
            @Param("coopId") Long cooperativeId,
            @Param("search") String search,
            Pageable pageable);

    @Query("""
            SELECT DISTINCT u FROM User u
            JOIN Field f ON f.farmerId = u.id
            WHERE f.cooperativeId = :coopId
              AND u.role = 'FARMER'
              AND u.isActive = true
            """)
    List<User> findActiveFarmersByCooperativeId(@Param("coopId") Long cooperativeId);
}
