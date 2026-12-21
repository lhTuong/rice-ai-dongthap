package vn.dongthap.riceai.field;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import vn.dongthap.riceai.common.BusinessException;
import vn.dongthap.riceai.common.ErrorCode;
import vn.dongthap.riceai.cooperative.Cooperative;
import vn.dongthap.riceai.cooperative.CooperativeRepository;
import vn.dongthap.riceai.cooperative.CooperativeService;
import vn.dongthap.riceai.cooperative.CooperativeStatus;
import vn.dongthap.riceai.field.FieldDtos.CreateCropRequest;
import vn.dongthap.riceai.field.FieldDtos.CreateFieldRequest;
import vn.dongthap.riceai.security.CustomUserDetails;
import vn.dongthap.riceai.user.Role;
import vn.dongthap.riceai.user.User;
import vn.dongthap.riceai.user.UserRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FieldCreationModesAndCropNssTest {

    @Mock
    private FieldRepository fieldRepository;
    @Mock
    private CooperativeRepository cooperativeRepository;
    @Mock
    private CooperativeService cooperativeService;
    @Mock
    private UserRepository userRepository;
    @Mock
    private FieldCropRepository cropRepository;

    @InjectMocks
    private FieldService fieldService;

    private final Cooperative laiVung = Cooperative.builder()
            .id(1L).code("HTX-LAIVUNG").name("HTX Lai Vung").district("Huyện Lai Vung")
            .centerLat(new BigDecimal("10.2905")).centerLng(new BigDecimal("105.6298"))
            .status(CooperativeStatus.ACTIVE).build();

    private final CustomUserDetails coopAdmin = new CustomUserDetails(User.builder()
            .id(2L).phone("0901000001").role(Role.COOP_ADMIN).cooperativeId(1L).isActive(true).build());

    private final CustomUserDetails farmer = new CustomUserDetails(User.builder()
            .id(4L).phone("0911111111").role(Role.FARMER).isActive(true).build());

    @Test
    void coopCreated_unregisteredPhoneLeavesFarmerIdNullForAutoClaim() {
        when(cooperativeService.findEntity(1L)).thenReturn(laiVung);
        when(userRepository.findByPhone("0999888777")).thenReturn(Optional.empty());
        when(fieldRepository.existsByCode(any())).thenReturn(false);
        when(fieldRepository.save(any(Field.class))).thenAnswer(inv -> {
            Field f = inv.getArgument(0);
            f.setId(50L);
            return f;
        });

        var res = fieldService.create(new CreateFieldRequest(
                null, "Ruộng hộ mới", FieldCreationMode.COOP_CREATED,
                1L, "0999888777", new BigDecimal("1.5"), null, null, "Ấp Tân Lộc"), coopAdmin);

        assertThat(res.farmerId()).isNull();
        assertThat(res.claimed()).isFalse();
        assertThat(res.latitude()).isEqualByComparingTo("10.2905");
        assertThat(res.longitude()).isEqualByComparingTo("105.6298");
    }

    @Test
    void oneTapGps_autoSelectsNearestCooperativeWhenOmitted() {
        when(cooperativeRepository.findNearestActiveCooperative(10.2921, 105.6312))
                .thenReturn(Optional.of(laiVung));
        when(fieldRepository.existsByCode(any())).thenReturn(false);
        when(fieldRepository.save(any(Field.class))).thenAnswer(inv -> inv.getArgument(0));

        var res = fieldService.create(new CreateFieldRequest(
                null, "Ruộng GPS 1 chạm", FieldCreationMode.ONE_TAP_GPS,
                null, null, new BigDecimal("0.8"),
                new BigDecimal("10.2921"), new BigDecimal("105.6312"), null), farmer);

        assertThat(res.cooperativeId()).isEqualTo(1L);
        assertThat(res.farmerId()).isEqualTo(4L);
        assertThat(res.claimed()).isTrue();
    }

    @Test
    void adminBoundary_usesCooperativeCenterWhenGpsOmitted() {
        when(cooperativeService.findEntity(1L)).thenReturn(laiVung);
        when(fieldRepository.existsByCode(any())).thenReturn(false);
        when(fieldRepository.save(any(Field.class))).thenAnswer(inv -> inv.getArgument(0));

        var res = fieldService.create(new CreateFieldRequest(
                null, "Ruộng theo địa giới", FieldCreationMode.ADMIN_BOUNDARY,
                1L, null, null, null, null, "Xã Tân Thành"), farmer);

        assertThat(res.latitude()).isEqualByComparingTo("10.2905");
        assertThat(res.longitude()).isEqualByComparingTo("105.6298");
    }

    @Test
    void fieldCrop_computesNssDaysAndBlocksDuplicateActiveCrop() {
        FieldCrop activeCrop = FieldCrop.builder()
                .id(10L).fieldId(1L).seasonCode("DX_2026_2027").seasonName("Đông Xuân")
                .sowingDate(LocalDate.now().minusDays(45)).status(CropStatus.ACTIVE).build();
        assertThat(FieldDtos.FieldCropResponse.from(activeCrop).nssDays()).isEqualTo(45L);

        Field ownedField = Field.builder().id(1L).cooperativeId(1L).farmerId(4L).build();
        when(fieldRepository.findById(1L)).thenReturn(Optional.of(ownedField));
        when(cropRepository.existsByFieldIdAndStatus(1L, CropStatus.ACTIVE)).thenReturn(true);

        FieldCropService cropService = new FieldCropService(cropRepository, fieldService);
        assertThatThrownBy(() -> cropService.create(1L, new CreateCropRequest(
                "HT_2027", "Hè Thu 2027", "OM18", LocalDate.now(), null), farmer))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(ErrorCode.ACTIVE_CROP_EXISTS);
    }
}
