package vn.dongthap.riceai.field;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FieldCropRepository extends JpaRepository<FieldCrop, Long> {

    List<FieldCrop> findByFieldIdOrderBySowingDateDesc(Long fieldId);

    boolean existsByFieldIdAndStatus(Long fieldId, CropStatus status);

    Optional<FieldCrop> findByIdAndFieldId(Long id, Long fieldId);

    Optional<FieldCrop> findFirstByFieldIdAndStatusOrderBySowingDateDesc(Long fieldId, CropStatus status);
}
