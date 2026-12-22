package vn.dongthap.riceai.diagnosis;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import vn.dongthap.riceai.diagnosis.DiagnosisMessageDtos.DiagnosisResultMessage;

@Slf4j
@Component
@RequiredArgsConstructor
public class DiagnosisResultConsumer {

    private final DiagnosisService diagnosisService;

    @RabbitListener(queues = DiagnosisRabbitConfig.RESULT_QUEUE)
    public void onResult(DiagnosisResultMessage message) {
        log.info("Nhận kết quả từ RabbitMQ result.q: jobId={}, diagnosisId={}, status={}",
                message.jobId(), message.diagnosisId(), message.status());
        diagnosisService.processDiagnosisResult(message);
    }
}
