package vn.dongthap.riceai.diagnosis;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import vn.dongthap.riceai.diagnosis.DiagnosisMessageDtos.DiagnosisRequestMessage;
import vn.dongthap.riceai.diagnosis.DiagnosisMessageDtos.DiagnosisResultMessage;

@Slf4j
@Component
@RequiredArgsConstructor
public class DiagnosisProducer {

    private final RabbitTemplate rabbitTemplate;

    public void sendDiagnosisRequest(DiagnosisRequestMessage message) {
        rabbitTemplate.convertAndSend(
                DiagnosisRabbitConfig.EXCHANGE,
                DiagnosisRabbitConfig.ROUTING_KEY_REQUEST,
                message);
        log.info("Đã đẩy job chẩn đoán vào RabbitMQ request.q: jobId={}, diagnosisId={}",
                message.jobId(), message.diagnosisId());
    }

    public void sendSimulatedResult(DiagnosisResultMessage message) {
        rabbitTemplate.convertAndSend(
                DiagnosisRabbitConfig.EXCHANGE,
                DiagnosisRabbitConfig.ROUTING_KEY_RESULT,
                message);
        log.info("Đã đẩy kết quả giả lập vào RabbitMQ result.q: jobId={}, diagnosisId={}, status={}",
                message.jobId(), message.diagnosisId(), message.status());
    }
}
