package vn.dongthap.riceai.diagnosis;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class DiagnosisRabbitConfig {

    public static final String EXCHANGE = "rice.diagnosis.exchange";
    public static final String DLX = "rice.diagnosis.dlx";
    public static final String REQUEST_QUEUE = "rice.diagnosis.request.q";
    public static final String RESULT_QUEUE = "rice.diagnosis.result.q";
    public static final String DLQ = "rice.diagnosis.dlq";
    public static final String ROUTING_KEY_REQUEST = "diagnosis.request";
    public static final String ROUTING_KEY_RESULT = "diagnosis.result";
    public static final String ROUTING_KEY_DLQ = "diagnosis.dlq";

    @Bean
    public DirectExchange diagnosisExchange() {
        return ExchangeBuilder.directExchange(EXCHANGE).durable(true).build();
    }

    @Bean
    public DirectExchange diagnosisDlx() {
        return ExchangeBuilder.directExchange(DLX).durable(true).build();
    }

    @Bean
    public Queue diagnosisDlq() {
        return QueueBuilder.durable(DLQ).build();
    }

    @Bean
    public Queue diagnosisRequestQueue() {
        return QueueBuilder.durable(REQUEST_QUEUE)
                .withArgument("x-dead-letter-exchange", DLX)
                .withArgument("x-dead-letter-routing-key", ROUTING_KEY_DLQ)
                .build();
    }

    @Bean
    public Queue diagnosisResultQueue() {
        return QueueBuilder.durable(RESULT_QUEUE)
                .withArgument("x-dead-letter-exchange", DLX)
                .withArgument("x-dead-letter-routing-key", ROUTING_KEY_DLQ)
                .build();
    }

    @Bean
    public Binding requestBinding() {
        return BindingBuilder.bind(diagnosisRequestQueue())
                .to(diagnosisExchange())
                .with(ROUTING_KEY_REQUEST);
    }

    @Bean
    public Binding resultBinding() {
        return BindingBuilder.bind(diagnosisResultQueue())
                .to(diagnosisExchange())
                .with(ROUTING_KEY_RESULT);
    }

    @Bean
    public Binding dlqBinding() {
        return BindingBuilder.bind(diagnosisDlq())
                .to(diagnosisDlx())
                .with(ROUTING_KEY_DLQ);
    }

    @Bean
    public MessageConverter jackson2JsonMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }

    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory, MessageConverter converter) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(converter);
        return template;
    }
}
