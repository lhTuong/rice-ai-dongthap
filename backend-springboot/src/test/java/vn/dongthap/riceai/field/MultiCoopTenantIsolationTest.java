package vn.dongthap.riceai.field;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import vn.dongthap.riceai.common.BusinessException;
import vn.dongthap.riceai.common.ErrorCode;
import vn.dongthap.riceai.common.SpatialUtils;
import vn.dongthap.riceai.cooperative.Cooperative;
import vn.dongthap.riceai.cooperative.CooperativeRepository;
import vn.dongthap.riceai.cooperative.CooperativeService;
import vn.dongthap.riceai.cooperative.CooperativeStatus;
import vn.dongthap.riceai.security.CustomUserDetails;
import vn.dongthap.riceai.user.Role;
import vn.dongthap.riceai.user.User;
import vn.dongthap.riceai.user.UserRepository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MultiCoopTenantIsolationTest {

    @Mock
    private FieldRepository fieldRepository;
    @Mock
    private CooperativeRepository cooperativeRepository;
    @Mock
    private CooperativeService cooperativeService;
    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private FieldService fieldService;

    private final CustomUserDetails laiVungAdmin = new CustomUserDetails(User.builder()
            .id(2L).phone("0901000001").fullName("QT HTX Lai Vung")
            .role(Role.COOP_ADMIN).cooperativeId(1L).isActive(true).build());

    private final CustomUserDetails multiCoopFarmer = new CustomUserDetails(User.builder()
            .id(4L).phone("0911111111").fullName("Lê Minh Tuấn")
            .role(Role.FARMER).cooperativeId(null).isActive(true).build());

    private final Field vinhThanhField = Field.builder()
            .id(2L).code("FLD-VT-001").name("Ruộng Vĩnh Thạnh")
            .cooperativeId(2L).farmerId(4L).ownerPhone("0911111111")
            .latitude(new BigDecimal("10.2395")).longitude(new BigDecimal("105.6641"))
            .location(SpatialUtils.toPoint(10.2395, 105.6641))
            .creationMode(FieldCreationMode.COOP_CREATED).build();

    private final Field laiVungField = Field.builder()
            .id(1L).code("FLD-LV-001").name("Ruộng Lai Vung")
            .cooperativeId(1L).farmerId(4L).ownerPhone("0911111111")
            .latitude(new BigDecimal("10.2921")).longitude(new BigDecimal("105.6312"))
            .location(SpatialUtils.toPoint(10.2921, 105.6312))
            .creationMode(FieldCreationMode.ONE_TAP_GPS).build();

    @Test
    void coopAdmin_cannotAccessFieldFromAnotherCooperative() {
        when(fieldRepository.findById(2L)).thenReturn(Optional.of(vinhThanhField));

        assertThatThrownBy(() -> fieldService.getById(2L, laiVungAdmin))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.TENANT_ACCESS_DENIED);
    }

    @Test
    void coopAdmin_cannotFilterListByAnotherCooperative() {
        assertThatThrownBy(() -> fieldService.list(laiVungAdmin, 2L, null, PageRequest.of(0, 10)))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.TENANT_ACCESS_DENIED);
    }

    @Test
    void farmer_canViewOwnFieldsAcrossMultipleCooperatives() {
        Cooperative lv = Cooperative.builder().id(1L).code("HTX-LV").name("HTX Lai Vung")
                .district("Lai Vung").status(CooperativeStatus.ACTIVE).build();
        Cooperative vt = Cooperative.builder().id(2L).code("HTX-VT").name("HTX Vĩnh Thạnh")
                .district("Lấp Vò").status(CooperativeStatus.ACTIVE).build();

        when(fieldRepository.search(null, 4L, null, PageRequest.of(0, 10)))
                .thenReturn(new PageImpl<>(List.of(laiVungField, vinhThanhField)));
        when(cooperativeRepository.findAllById(Set.of(1L, 2L))).thenReturn(List.of(lv, vt));

        var res = fieldService.list(multiCoopFarmer, null, null, PageRequest.of(0, 10));
        assertThat(res.getItems()).hasSize(2);
        assertThat(res.getItems()).extracting("cooperativeId").containsExactlyInAnyOrder(1L, 2L);
    }
}
