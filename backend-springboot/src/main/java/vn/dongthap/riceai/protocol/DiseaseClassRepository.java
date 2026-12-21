package vn.dongthap.riceai.protocol;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DiseaseClassRepository extends JpaRepository<DiseaseClass, Byte> {
    List<DiseaseClass> findAllByOrderByIdAsc();
}
