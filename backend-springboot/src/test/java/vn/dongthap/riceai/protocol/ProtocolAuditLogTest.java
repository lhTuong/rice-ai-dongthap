package vn.dongthap.riceai.protocol;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import vn.dongthap.riceai.protocol.ProtocolDtos.CreateProtocolRequest;
import vn.dongthap.riceai.protocol.ProtocolDtos.DeactivateProtocolRequest;
import vn.dongthap.riceai.protocol.ProtocolDtos.UpdateProtocolRequest;
import vn.dongthap.riceai.security.CustomUserDetails;
import vn.dongthap.riceai.user.Role;
import vn.dongthap.riceai.user.User;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProtocolAuditLogTest {

    @Mock
    private DiseaseClassRepository diseaseClassRepository;
    @Mock
    private TreatmentProtocolRepository protocolRepository;
    @Mock
    private ProtocolAuditLogRepository auditLogRepository;

    private ProtocolService protocolService;

    private final CustomUserDetails sysAdmin = new CustomUserDetails(User.builder()
            .id(1L).phone("0900000001").role(Role.SYSTEM_ADMIN).isActive(true).build());

    private final DiseaseClass blast = DiseaseClass.builder()
            .id((byte) 1).code("Blast").nameVi("Bệnh đạo ôn").pathogenType(PathogenType.FUNGUS)
            .supportsSegmentation(true).build();

    @BeforeEach
    void setUp() {
        protocolService = new ProtocolService(
                diseaseClassRepository, protocolRepository, auditLogRepository, new ObjectMapper());
    }

    @Test
    void createUpdateDeactivate_recordsMandatoryAuditLogsAndIncrementsVersion() {
        // CREATE
        when(diseaseClassRepository.findById((byte) 1)).thenReturn(Optional.of(blast));
        when(protocolRepository.existsByDiseaseClassIdAndSeverityLevel((byte) 1, SeverityLevel.HEAVY))
                .thenReturn(false);
        when(protocolRepository.save(any(TreatmentProtocol.class))).thenAnswer(inv -> {
            TreatmentProtocol p = inv.getArgument(0);
            if (p.getId() == null) p.setId(100L);
            return p;
        });

        var created = protocolService.create(new CreateProtocolRequest(
                (byte) 1, SeverityLevel.HEAVY, "Cảnh báo đạo ôn nặng",
                "Khoanh vùng xử lý sớm", "Nguyên tắc 4 đúng",
                "Chỉ mang tính tham khảo", "Chi cục BVTV Đồng Tháp", "Thêm phác đồ mức nặng"), sysAdmin);

        assertThat(created.version()).isEqualTo(1);
        ArgumentCaptor<ProtocolAuditLog> logCap = ArgumentCaptor.forClass(ProtocolAuditLog.class);
        verify(auditLogRepository).save(logCap.capture());
        assertThat(logCap.getValue().getAction()).isEqualTo(AuditAction.CREATE);
        assertThat(logCap.getValue().getOldValueJson()).isNull();
        assertThat(logCap.getValue().getNewValueJson()).contains("HEAVY");

        // UPDATE
        TreatmentProtocol existing = TreatmentProtocol.builder()
                .id(100L).diseaseClassId((byte) 1).severityLevel(SeverityLevel.HEAVY)
                .summary("Cảnh báo cũ").recommendedActions("A").fourRightsGuidance("B")
                .disclaimer("C").version(1).isActive(true).updatedBy(1L).build();
        when(protocolRepository.findById(100L)).thenReturn(Optional.of(existing));

        var updated = protocolService.update(100L, new UpdateProtocolRequest(
                "Cảnh báo mới", "A2", "B2", "C2", "BVTV 2026", "Cập nhật khuyến cáo 2026"), sysAdmin);
        assertThat(updated.version()).isEqualTo(2);

        // DEACTIVATE
        var deactivated = protocolService.deactivate(100L,
                new DeactivateProtocolRequest("Tạm ngưng để rà soát"), sysAdmin);
        assertThat(deactivated.isActive()).isFalse();
        assertThat(deactivated.version()).isEqualTo(3);
    }
}
