package vn.dongthap.riceai.field;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import vn.dongthap.riceai.common.BusinessException;
import vn.dongthap.riceai.common.ErrorCode;
import vn.dongthap.riceai.common.PageResponse;
import vn.dongthap.riceai.common.SpatialUtils;
import vn.dongthap.riceai.cooperative.Cooperative;
import vn.dongthap.riceai.cooperative.CooperativeRepository;
import vn.dongthap.riceai.cooperative.CooperativeService;
import vn.dongthap.riceai.cooperative.CooperativeStatus;
import vn.dongthap.riceai.field.FieldDtos.*;
import vn.dongthap.riceai.security.CustomUserDetails;
import vn.dongthap.riceai.security.SecurityUtils;
import vn.dongthap.riceai.user.Role;
import vn.dongthap.riceai.user.User;
import vn.dongthap.riceai.user.UserRepository;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class FieldService {

    private final FieldRepository fieldRepository;
    private final CooperativeRepository cooperativeRepository;
    private final CooperativeService cooperativeService;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public PageResponse<FieldResponse> list(
            CustomUserDetails currentUser,
            Long requestedCoopId,
            String search,
            Pageable pageable) {
        String keyword = StringUtils.hasText(search) ? search.trim() : null;
        Long filterCoopId;
        Long filterFarmerId = null;

        if (SecurityUtils.isSystemAdmin(currentUser)) {
            filterCoopId = requestedCoopId;
        } else if (SecurityUtils.isCoopAdmin(currentUser)) {
            if (currentUser.getCooperativeId() == null) {
                throw new BusinessException(ErrorCode.FORBIDDEN, "Tài khoản quản trị HTX chưa được gắn Hợp tác xã");
            }
            if (requestedCoopId != null && !requestedCoopId.equals(currentUser.getCooperativeId())) {
                throw new BusinessException(ErrorCode.TENANT_ACCESS_DENIED);
            }
            filterCoopId = currentUser.getCooperativeId();
        } else {
            // FARMER: xem các thửa ruộng của chính mình (có thể lọc theo từng HTX nếu có ruộng đa HTX)
            filterFarmerId = currentUser.getId();
            filterCoopId = requestedCoopId;
        }

        Page<Field> page = fieldRepository.search(filterCoopId, filterFarmerId, keyword, pageable);
        Map<Long, Cooperative> coopMap = cooperativeRepository.findAllById(
                        page.getContent().stream().map(Field::getCooperativeId).collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(Cooperative::getId, Function.identity()));

        return PageResponse.from(page, f -> FieldResponse.from(f, coopMap.get(f.getCooperativeId())));
    }

    @Transactional(readOnly = true)
    public FieldResponse getById(Long id, CustomUserDetails currentUser) {
        Field field = findAndAuthorize(id, currentUser);
        Cooperative coop = cooperativeService.findEntity(field.getCooperativeId());
        return FieldResponse.from(field, coop);
    }

    @Transactional
    public FieldResponse create(CreateFieldRequest req, CustomUserDetails currentUser) {
        Cooperative coop;
        Long farmerId;
        String ownerPhone;
        BigDecimal lat;
        BigDecimal lng;

        switch (req.creationMode()) {
            case COOP_CREATED -> {
                if (SecurityUtils.isFarmer(currentUser)) {
                    throw new BusinessException(ErrorCode.FORBIDDEN,
                            "Chỉ COOP_ADMIN hoặc SYSTEM_ADMIN được tạo thửa theo chế độ COOP_CREATED");
                }
                if (SecurityUtils.isCoopAdmin(currentUser)) {
                    if (currentUser.getCooperativeId() == null) {
                        throw new BusinessException(ErrorCode.FORBIDDEN, "Tài khoản quản trị HTX chưa gắn HTX");
                    }
                    if (req.cooperativeId() != null && !req.cooperativeId().equals(currentUser.getCooperativeId())) {
                        throw new BusinessException(ErrorCode.TENANT_ACCESS_DENIED);
                    }
                    coop = cooperativeService.findEntity(currentUser.getCooperativeId());
                } else {
                    if (req.cooperativeId() == null) {
                        throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Phải chọn cooperativeId");
                    }
                    coop = cooperativeService.findEntity(req.cooperativeId());
                }
                ensureActiveCooperative(coop);

                if (!StringUtils.hasText(req.ownerPhone())) {
                    throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                            "Chế độ COOP_CREATED bắt buộc nhập ownerPhone của hộ nông dân");
                }
                ownerPhone = req.ownerPhone().trim();
                farmerId = userRepository.findByPhone(ownerPhone)
                        .filter(u -> u.getRole() == Role.FARMER)
                        .map(User::getId)
                        .orElse(null);

                lat = req.latitude() != null ? req.latitude() : coop.getCenterLat();
                lng = req.longitude() != null ? req.longitude() : coop.getCenterLng();
            }

            case ONE_TAP_GPS -> {
                if (!SecurityUtils.isFarmer(currentUser)) {
                    throw new BusinessException(ErrorCode.FORBIDDEN,
                            "Chế độ ONE_TAP_GPS dành cho tài khoản Nông dân (FARMER)");
                }
                if (req.latitude() == null || req.longitude() == null) {
                    throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                            "Chế độ ONE_TAP_GPS bắt buộc gửi tọa độ latitude và longitude");
                }
                lat = req.latitude();
                lng = req.longitude();
                if (req.cooperativeId() != null) {
                    coop = cooperativeService.findEntity(req.cooperativeId());
                } else {
                    coop = cooperativeRepository.findNearestActiveCooperative(lat.doubleValue(), lng.doubleValue())
                            .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND,
                                    "Không tìm thấy Hợp tác xã hoạt động gần tọa độ này"));
                }
                ensureActiveCooperative(coop);
                farmerId = currentUser.getId();
                ownerPhone = currentUser.getPhone();
            }

            case ADMIN_BOUNDARY -> {
                if (!SecurityUtils.isFarmer(currentUser)) {
                    throw new BusinessException(ErrorCode.FORBIDDEN,
                            "Chế độ ADMIN_BOUNDARY dành cho tài khoản Nông dân (FARMER)");
                }
                if (req.cooperativeId() == null) {
                    throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                            "Chế độ ADMIN_BOUNDARY bắt buộc chọn Hợp tác xã (cooperativeId)");
                }
                coop = cooperativeService.findEntity(req.cooperativeId());
                ensureActiveCooperative(coop);
                lat = req.latitude() != null ? req.latitude() : coop.getCenterLat();
                lng = req.longitude() != null ? req.longitude() : coop.getCenterLng();
                farmerId = currentUser.getId();
                ownerPhone = currentUser.getPhone();
            }

            default -> throw new BusinessException(ErrorCode.INVALID_REQUEST, "Chế độ tạo thửa ruộng không hợp lệ");
        }

        String code = StringUtils.hasText(req.code())
                ? req.code().trim().toUpperCase()
                : generateFieldCode(coop);
        if (fieldRepository.existsByCode(code)) {
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, "Mã thửa ruộng đã tồn tại: " + code);
        }

        Field field = Field.builder()
                .code(code)
                .name(req.name().trim())
                .cooperativeId(coop.getId())
                .farmerId(farmerId)
                .ownerPhone(ownerPhone)
                .areaHa(req.areaHa())
                .latitude(lat)
                .longitude(lng)
                .location(SpatialUtils.toPoint(lat, lng))
                .creationMode(req.creationMode())
                .addressNote(req.addressNote())
                .createdBy(currentUser.getId())
                .build();

        return FieldResponse.from(fieldRepository.save(field), coop);
    }

    @Transactional
    public FieldResponse update(Long id, UpdateFieldRequest req, CustomUserDetails currentUser) {
        Field field = findAndAuthorize(id, currentUser);
        field.setName(req.name().trim());
        if (req.areaHa() != null) {
            field.setAreaHa(req.areaHa());
        }
        if (req.latitude() != null && req.longitude() != null) {
            field.setLatitude(req.latitude());
            field.setLongitude(req.longitude());
            field.setLocation(SpatialUtils.toPoint(req.latitude(), req.longitude()));
        }
        if (req.addressNote() != null) {
            field.setAddressNote(req.addressNote());
        }
        Cooperative coop = cooperativeService.findEntity(field.getCooperativeId());
        return FieldResponse.from(fieldRepository.save(field), coop);
    }

    @Transactional
    public void delete(Long id, CustomUserDetails currentUser) {
        Field field = findAndAuthorize(id, currentUser);
        fieldRepository.delete(field);
    }

    public Field findAndAuthorize(Long fieldId, CustomUserDetails currentUser) {
        Field field = fieldRepository.findById(fieldId)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Không tìm thấy thửa ruộng với ID: " + fieldId));
        assertCanAccessField(field, currentUser);
        return field;
    }

    public void assertCanAccessField(Field field, CustomUserDetails user) {
        if (SecurityUtils.isSystemAdmin(user)) {
            return;
        }
        if (SecurityUtils.isCoopAdmin(user)) {
            if (user.getCooperativeId() == null || !field.getCooperativeId().equals(user.getCooperativeId())) {
                throw new BusinessException(ErrorCode.TENANT_ACCESS_DENIED);
            }
            return;
        }
        if (!user.getId().equals(field.getFarmerId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Bạn không có quyền truy cập thửa ruộng này");
        }
    }

    private void ensureActiveCooperative(Cooperative coop) {
        if (coop.getStatus() != CooperativeStatus.ACTIVE) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "Hợp tác xã đang tạm ngưng hoạt động");
        }
    }

    private String generateFieldCode(Cooperative coop) {
        String shortCode = coop.getCode().replace("HTX-", "");
        if (shortCode.length() > 6) {
            shortCode = shortCode.substring(0, 6);
        }
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
        return "FLD-" + shortCode + "-" + suffix;
    }
}
