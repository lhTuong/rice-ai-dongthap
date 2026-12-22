package vn.dongthap.riceai.protocol;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DiseaseClassRepository extends JpaRepository<DiseaseClass, Byte> {
    List<DiseaseClass> findAllByOrderByIdAsc();
    Optional<DiseaseClass> findByCode(String code);
}
