package com.snkrlab.analytics;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;
@Configuration
public class KafkaConfig {
    @Bean public DefaultErrorHandler kafkaErrorHandler() {
        // Eventos inválidos ya se filtran en el consumidor. Una caída de DynamoDB
        // debe detener el avance del offset, nunca descartar el evento válido.
        return new DefaultErrorHandler(new FixedBackOff(1000L, FixedBackOff.UNLIMITED_ATTEMPTS));
    }
}