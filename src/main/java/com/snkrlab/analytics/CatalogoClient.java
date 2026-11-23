package com.snkrlab.analytics;

import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public class CatalogoClient {
    public record Producto(long id, String marca, String modelo) {}
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(2)).build();
    private final URI url;
    private final ObjectMapper mapper;

    public CatalogoClient(@Value("${app.productos.url}") String url, ObjectMapper mapper) {
        this.url = URI.create(url);
        this.mapper = mapper;
    }

    public Map<Long, Producto> obtener() {
        try {
            var request = HttpRequest.newBuilder(url).timeout(Duration.ofSeconds(3))
                    .header("Accept", "application/json").GET().build();
            var response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) throw new IllegalStateException();
            var json = mapper.readTree(response.body());
            if (json == null || !json.isArray()) throw new IllegalStateException();
            Map<Long, Producto> productos = new LinkedHashMap<>();
            for (var item : json) {
                var id = item.path("id");
                if (!id.isIntegralNumber() || !id.canConvertToLong() || id.asLong() <= 0) continue;
                String marca = item.path("marca").isTextual() ? item.path("marca").asText() : "";
                String modelo = item.path("modelo").isTextual() ? item.path("modelo").asText() : "";
                productos.putIfAbsent(id.asLong(), new Producto(id.asLong(), normalizar(marca), normalizar(modelo)));
            }
            return productos;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } catch (Exception ex) {
            LoggerFactory.getLogger(CatalogoClient.class).warn("Catalogo no disponible; recomendaciones vacias");
        }
        return Map.of();
    }

    private static String normalizar(String valor) {
        return valor.strip().toLowerCase(Locale.ROOT);
    }
}