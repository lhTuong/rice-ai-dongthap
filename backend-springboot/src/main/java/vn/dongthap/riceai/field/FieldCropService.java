package vn.dongthap.riceai.field;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.dongthap.riceai.common.BusinessException;
import vn.dongthap.riceai.common.ErrorCode;
import vn.dongthap.riceai.field.FieldDtos.*;
import vn.dongthap.riceai.security.CustomUserDetails;

import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class FieldCropService {

    private final FieldCropRepository cropRepository;
    private final FieldService fieldService;

    @Transactional(readOnly = true)
    public List<FieldCropResponse> listByField(Long fieldId, CustomUserDetails currentUser) {
        fieldService.findAndAuthorize(fieldId, currentUser);
        return cropRepository.findByFieldIdOrderBySowingDateDesc(fieldId).stream()
                .map(FieldCropResponse::from)
                .toList();
    }

    @Transactional
    public FieldCropResponse create(Long fieldId, CreateCropRequest req, CustomUserDetails currentUser) {
        fieldService.findAndAuthorize(fieldId, currentUser);
        if (cropRepository.existsByFieldIdAndStatus(fieldId, CropStatus.ACTIVE)) {
            throw new BusinessException(ErrorCode.ACTIVE_CROP_EXISTS);
        }
        if (req.expectedHarvestDate() != null && req.expectedHarvestDate().isBefore(req.sowingDate())) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Ngày dự kiến thu hoạch không thể trước ngày sạ");
        }

        FieldCrop crop = FieldCrop.builder()
                .fieldId(fieldId)
                .seasonCode(req.seasonCode().trim().toUpperCase())
                .seasonName(req.seasonName().trim())
                .riceVariety(req.riceVariety())
                .sowingDate(req.sowingDate())
                .expectedHarvestDate(req.expectedHarvestDate())
                .status(CropStatus.ACTIVE)
                .build();

        return FieldCropResponse.from(cropRepository.save(crop));
    }

    @Transactional
    public FieldCropResponse markHarvested(
            Long fieldId,
            Long cropId,
            HarvestCropRequest req,
            CustomUserDetails currentUser) {
        fieldService.findAndAuthorize(fieldId, currentUser);
        FieldCrop crop = cropRepository.findByIdAndFieldId(cropId, fieldId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Không tìm thấy mùa vụ với ID: " + cropId));

        LocalDate harvestDate = (req != null && req.actualHarvestDate() != null)
                ? req.actualHarvestDate()
                : LocalDate.now();
        if (harvestDate.isBefore(crop.getSowingDate())) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Ngày thu hoạch thực tế không thể trước ngày sạ");
        }

        crop.setActualHarvestDate(harvestDate);
        crop.setStatus(CropStatus.HARVESTED);
        return FieldCropResponse.from(cropRepository.save(crop));
    }
}
