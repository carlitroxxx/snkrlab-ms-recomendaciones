package com.snkrlab.analytics;

import java.time.Instant;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public class NavegacionConsumer {
    private static final Logger log = LoggerFactory.getLogger(NavegacionConsumer.class);
    private final ObjectMapper mapper;
    private final RecomendacionService service;

    public NavegacionConsumer(ObjectMapper mapper, RecomendacionService service) {
        this.mapper = mapper;
        this.service = service;
    }

    @KafkaListener(topics = {"snkrlab-navegacion", "snkrlab-carrito-eventos"})
    public void consumir(ConsumerRecord<String, String> record) {
        String usuario;
        long producto;
        int incremento;
        Instant fechaEvento;
        try {
            JsonNode evento = mapper.readTree(record.value());
            if (evento == null || !evento.isObject()) throw new IllegalArgumentException();
            JsonNode id = evento.path("productoId");
            if (!id.isIntegralNumber() || !id.canConvertToLong() || id.asLong() <= 0)
                throw new IllegalArgumentException();
            producto = id.asLong();
            JsonNode tipo = evento.path("tipo");
            if (!tipo.isTextual()) throw new IllegalArgumentException();
            incremento = switch (tipo.asText()) {
                case "PRODUCTO_VISTO" -> 1;
                case "PRODUCTO_AGREGADO_CARRITO" -> 3;
                case "PRODUCTO_ELIMINADO_CARRITO" -> -1;
                default -> throw new IllegalArgumentException();
            };
            JsonNode fecha = evento.path("fechaHora");
            if (!fecha.isTextual()) throw new IllegalArgumentException();
            fechaEvento = Instant.parse(fecha.asText());
            JsonNode usuarioNode = evento.path("usuarioId");
            if (usuarioNode.isMissingNode() || usuarioNode.isNull()) return;
            if (!usuarioNode.isTextual()) throw new IllegalArgumentException();
            usuario = usuarioNode.asText();
            if (usuario.isBlank()) return;
        } catch (RuntimeException ex) {
            // No registrar el payload ni identificadores privados.
            log.warn("Evento invalido descartado: particion={}, offset={}",
                    record.partition(), record.offset());
            return;
        }
        service.registrar(usuario, producto, incremento, fechaEvento,
                record.topic() + ":" + record.partition() + ":" + record.offset());
    }
}
