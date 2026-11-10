package com.snkrlab.analytics;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
public class KafkaConfig {
    @Bean
    public DefaultErrorHandler kafkaErrorHandler() {
        return new DefaultErrorHandler((record, error) ->
                LoggerFactory.getLogger(KafkaConfig.class).error(
                        "Evento descartado tras reintentos: particion={}, offset={}",
                        record.partition(), record.offset()),
                new FixedBackOff(1000L, 2L));
    }
}
