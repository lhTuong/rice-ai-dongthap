package vn.dongthap.riceai.cooperative;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import vn.dongthap.riceai.common.BusinessException;
import vn.dongthap.riceai.common.ErrorCode;
import vn.dongthap.riceai.common.SpatialUtils;
import vn.dongthap.riceai.cooperative.CooperativeDtos.*;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CooperativeService {

    private final CooperativeRepository cooperativeRepository;

    @Transactional(readOnly = true)
    public List<CooperativeResponse> list(String district, String commune, CooperativeStatus status) {
        String d = StringUtils.hasText(district) ? district.trim() : null;
        String c = StringUtils.hasText(commune) ? commune.trim() : null;
        return cooperativeRepository.search(d, c, status).stream()
                .map(CooperativeResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public CooperativeResponse getById(Long id) {
        return CooperativeResponse.from(findEntity(id));
    }

    @Transactional
    public CooperativeResponse create(CreateCooperativeRequest req) {
        String code = req.code().trim().toUpperCase();
        if (cooperativeRepository.existsByCode(code)) {
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, "Mã Hợp tác xã đã tồn tại: " + code);
        }

        Cooperative coop = Cooperative.builder()
                .code(code)
                .name(req.name().trim())
                .province(StringUtils.hasText(req.province()) ? req.province().trim() : "Đồng Tháp")
                .district(req.district().trim())
                .commune(req.commune().trim())
                .centerLat(req.centerLat())
                .centerLng(req.centerLng())
                .centerLocation(SpatialUtils.toPoint(req.centerLat(), req.centerLng()))
                .status(CooperativeStatus.ACTIVE)
                .build();

        return CooperativeResponse.from(cooperativeRepository.save(coop));
    }

    @Transactional
    public CooperativeResponse update(Long id, UpdateCooperativeRequest req) {
        Cooperative coop = findEntity(id);
        coop.setName(req.name().trim());
        if (StringUtils.hasText(req.province())) {
            coop.setProvince(req.province().trim());
        }
        coop.setDistrict(req.district().trim());
        coop.setCommune(req.commune().trim());
        coop.setCenterLat(req.centerLat());
        coop.setCenterLng(req.centerLng());
        coop.setCenterLocation(SpatialUtils.toPoint(req.centerLat(), req.centerLng()));
        return CooperativeResponse.from(cooperativeRepository.save(coop));
    }

    @Transactional
    public CooperativeResponse updateStatus(Long id, CooperativeStatus status) {
        Cooperative coop = findEntity(id);
        coop.setStatus(status);
        return CooperativeResponse.from(cooperativeRepository.save(coop));
    }

    public Cooperative findEntity(Long id) {
        return cooperativeRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Không tìm thấy Hợp tác xã với ID: " + id));
    }
}
