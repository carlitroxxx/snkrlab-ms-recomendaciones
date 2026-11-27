package com.snkrlab.analytics;
import java.net.URI;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;

@Configuration
public class DynamoConfig {
    @Bean(destroyMethod="close")
    public DynamoDbClient dynamoDbClient(@Value("${app.dynamodb.region}") String region,
            @Value("${app.dynamodb.endpoint}") String endpoint) {
        var builder=DynamoDbClient.builder().region(Region.of(region))
            .overrideConfiguration(c -> c.apiCallTimeout(Duration.ofSeconds(10)).apiCallAttemptTimeout(Duration.ofSeconds(3)));
        if (!endpoint.isBlank()) builder.endpointOverride(URI.create(endpoint));
        // Sin credenciales estáticas: cadena predeterminada del SDK, también en local.
        return builder.build();
    }
}
