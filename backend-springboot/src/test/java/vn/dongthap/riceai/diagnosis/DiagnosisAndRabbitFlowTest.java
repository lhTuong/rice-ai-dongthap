package vn.dongthap.riceai.diagnosis;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import vn.dongthap.riceai.diagnosis.DiagnosisMessageDtos.DiagnosisRequestMessage;
import vn.dongthap.riceai.diagnosis.DiagnosisMessageDtos.DiagnosisResultMessage;
import vn.dongthap.riceai.field.CropStatus;
import vn.dongthap.riceai.field.Field;
import vn.dongthap.riceai.field.FieldCrop;
import vn.dongthap.riceai.field.FieldCropRepository;
import vn.dongthap.riceai.field.FieldService;
import vn.dongthap.riceai.notification.FcmPushService;
import vn.dongthap.riceai.protocol.DiseaseClass;
import vn.dongthap.riceai.protocol.DiseaseClassRepository;
import vn.dongthap.riceai.protocol.PathogenType;
import vn.dongthap.riceai.protocol.SeverityLevel;
import vn.dongthap.riceai.protocol.TreatmentProtocol;
import vn.dongthap.riceai.protocol.TreatmentProtocolRepository;
import vn.dongthap.riceai.security.CustomUserDetails;
import vn.dongthap.riceai.storage.MinioStorageService;
import vn.dongthap.riceai.user.Role;
import vn.dongthap.riceai.user.User;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DiagnosisAndRabbitFlowTest {

    @Mock private DiagnosisRepository diagnosisRepository;
    @Mock private FieldService fieldService;
    @Mock private FieldCropRepository fieldCropRepository;
    @Mock private DiseaseClassRepository diseaseClassRepository;
    @Mock private TreatmentProtocolRepository protocolRepository;
    @Mock private MinioStorageService minioStorageService;
    @Mock private DiagnosisProducer diagnosisProducer;
    @Mock private FcmPushService fcmPushService;

    private DiagnosisService diagnosisService;

    private final CustomUserDetails farmer = new CustomUserDetails(User.builder()
            .id(4L).phone("0911111111").role(Role.FARMER).isActive(true).build());

    private final DiseaseClass blast = DiseaseClass.builder()
            .id((byte) 1).code("Blast").nameVi("Bệnh đạo ôn").pathogenType(PathogenType.FUNGUS).build();

    private final DiseaseClass healthy = DiseaseClass.builder()
            .id((byte) 0).code("Healthy").nameVi("Lúa khỏe mạnh").pathogenType(PathogenType.NONE).build();

    @BeforeEach
    void setUp() {
        DiagnosisProperties props = new DiagnosisProperties();
        diagnosisService = new DiagnosisService(
                diagnosisRepository, fieldService, fieldCropRepository,
                diseaseClassRepository, protocolRepository, minioStorageService,
                diagnosisProducer, fcmPushService, props);
    }

    @Test
    void submitDiagnosis_uploadsToMinioAndPublishesRabbitRequest() {
        Field field = Field.builder().id(1L).cooperativeId(1L).farmerId(4L).build();
        FieldCrop crop = FieldCrop.builder().id(1L).fieldId(1L).sowingDate(LocalDate.now().minusDays(20))
                .status(CropStatus.ACTIVE).build();
        MockMultipartFile file = new MockMultipartFile("image", "leaf.jpg", "image/jpeg", new byte[]{1, 2, 3});

        when(fieldService.findAndAuthorize(1L, farmer)).thenReturn(field);
        when(fieldCropRepository.findFirstByFieldIdAndStatusOrderBySowingDateDesc(1L, CropStatus.ACTIVE))
                .thenReturn(Optional.of(crop));
        when(minioStorageService.uploadDiagnosisImage(eq(1L), eq(1L), any(), eq(file)))
                .thenReturn("2026/12/coop-1/field-1/abc.jpg");
        when(minioStorageService.getImagesBucket()).thenReturn("rice-images");
        when(minioStorageService.getPresignedUrl("rice-images", "2026/12/coop-1/field-1/abc.jpg"))
                .thenReturn("http://localhost:9000/presigned");
        when(diagnosisRepository.save(any(Diagnosis.class))).thenAnswer(inv -> {
            Diagnosis d = inv.getArgument(0);
            d.setId(55L);
            return d;
        });

        var res = diagnosisService.submitDiagnosis(1L, file, SourceMode.ONLINE, farmer);

        assertThat(res.status()).isEqualTo(DiagnosisStatus.PENDING);
        assertThat(res.imageUrl()).isEqualTo("http://localhost:9000/presigned");
        ArgumentCaptor<DiagnosisRequestMessage> cap = ArgumentCaptor.forClass(DiagnosisRequestMessage.class);
        verify(diagnosisProducer).sendDiagnosisRequest(cap.capture());
        assertThat(cap.getValue().diagnosisId()).isEqualTo(55L);
        assertThat(cap.getValue().nssDays()).isEqualTo(20L);
    }

    @Test
    void processResult_lowConfidenceAbstainsWithNullProtocolAndPendingReview() {
        Diagnosis pending = Diagnosis.builder().id(10L).jobId("j-10").submittedBy(4L)
                .cooperativeId(1L).status(DiagnosisStatus.PENDING).reviewStatus(ReviewStatus.NOT_REQUIRED).build();
        when(diagnosisRepository.findById(10L)).thenReturn(Optional.of(pending));
        when(diseaseClassRepository.findByCode("Blast")).thenReturn(Optional.of(blast));
        when(diagnosisRepository.save(any(Diagnosis.class))).thenAnswer(inv -> inv.getArgument(0));

        diagnosisService.processDiagnosisResult(DiagnosisResultMessage.builder()
                .diagnosisId(10L).jobId("j-10").status("COMPLETED")
                .gatekeeperPassed(true).predictedClassCode("Blast")
                .calibratedConfidence(new BigDecimal("0.5200"))
                .severityLevel("MEDIUM").build());

        assertThat(pending.getProtocolId()).isNull();
        assertThat(pending.getAlertLevel()).isEqualTo(AlertLevel.YELLOW);
        assertThat(pending.getReviewStatus()).isEqualTo(ReviewStatus.PENDING_REVIEW);
        verifyNoInteractions(protocolRepository);
    }

    @Test
    void processResult_highConfidenceHealthyOrLight_returnsGreenNotRequired() {
        Diagnosis pending = Diagnosis.builder().id(11L).jobId("j-11").submittedBy(4L)
                .cooperativeId(1L).status(DiagnosisStatus.PENDING).reviewStatus(ReviewStatus.NOT_REQUIRED).build();
        TreatmentProtocol p = TreatmentProtocol.builder().id(1L).build();
        when(diagnosisRepository.findById(11L)).thenReturn(Optional.of(pending));
        when(diseaseClassRepository.findByCode("Healthy")).thenReturn(Optional.of(healthy));
        when(protocolRepository.findFirstByDiseaseClassIdAndSeverityLevelAndIsActiveTrue((byte) 0, SeverityLevel.NONE))
                .thenReturn(Optional.of(p));
        when(diagnosisRepository.save(any(Diagnosis.class))).thenAnswer(inv -> inv.getArgument(0));

        diagnosisService.processDiagnosisResult(DiagnosisResultMessage.builder()
                .diagnosisId(11L).jobId("j-11").status("COMPLETED")
                .gatekeeperPassed(true).predictedClassCode("Healthy")
                .calibratedConfidence(new BigDecimal("0.9100"))
                .severityLevel("NONE").build());

        assertThat(pending.getProtocolId()).isEqualTo(1L);
        assertThat(pending.getAlertLevel()).isEqualTo(AlertLevel.GREEN);
        assertThat(pending.getReviewStatus()).isEqualTo(ReviewStatus.NOT_REQUIRED);
    }

    @Test
    void processResult_mediumAndHeavyZones_assignProperAlertsAndReview() {
        TreatmentProtocol p = TreatmentProtocol.builder().id(2L).build();
        when(diseaseClassRepository.findByCode("Blast")).thenReturn(Optional.of(blast));
        when(protocolRepository.findFirstByDiseaseClassIdAndSeverityLevelAndIsActiveTrue(eq((byte) 1), any()))
                .thenReturn(Optional.of(p));
        when(diagnosisRepository.save(any(Diagnosis.class))).thenAnswer(inv -> inv.getArgument(0));

        Diagnosis med = Diagnosis.builder().id(12L).submittedBy(4L).cooperativeId(1L).status(DiagnosisStatus.PENDING).build();
        when(diagnosisRepository.findById(12L)).thenReturn(Optional.of(med));
        diagnosisService.processDiagnosisResult(DiagnosisResultMessage.builder()
                .diagnosisId(12L).status("COMPLETED").predictedClassCode("Blast")
                .calibratedConfidence(new BigDecimal("0.7800")).severityLevel("MEDIUM").build());
        assertThat(med.getAlertLevel()).isEqualTo(AlertLevel.YELLOW);
        assertThat(med.getReviewStatus()).isEqualTo(ReviewStatus.PENDING_REVIEW);
        assertThat(med.getProtocolId()).isEqualTo(2L);

        Diagnosis heavy = Diagnosis.builder().id(13L).submittedBy(4L).cooperativeId(1L).status(DiagnosisStatus.PENDING).build();
        when(diagnosisRepository.findById(13L)).thenReturn(Optional.of(heavy));
        diagnosisService.processDiagnosisResult(DiagnosisResultMessage.builder()
                .diagnosisId(13L).status("COMPLETED").predictedClassCode("Blast")
                .calibratedConfidence(new BigDecimal("0.9400")).severityLevel("HEAVY").build());
        assertThat(heavy.getAlertLevel()).isEqualTo(AlertLevel.RED);
        assertThat(heavy.getReviewStatus()).isEqualTo(ReviewStatus.PENDING_REVIEW);
        assertThat(heavy.getProtocolId()).isEqualTo(2L);
    }

    @Test
    void processResult_unknownDiagnosisId_throwsForRetryThenDlq() {
        when(diagnosisRepository.findById(999999L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> diagnosisService.processDiagnosisResult(
                DiagnosisResultMessage.builder().diagnosisId(999999L).status("COMPLETED").build()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
