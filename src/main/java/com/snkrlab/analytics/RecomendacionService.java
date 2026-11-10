package com.snkrlab.analytics;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class RecomendacionService {
    private final Map<String, Map<Long, Long>> puntuaciones = new HashMap<>();
    public record Recomendacion(Long productoId, long puntuacion) {}

    public synchronized void registrar(String usuario, long producto, int incremento) {
        var productos = puntuaciones.computeIfAbsent(usuario, key -> new HashMap<>());
        long anterior = productos.getOrDefault(producto, 0L);
        long nueva = incremento > 0 && anterior > Long.MAX_VALUE - incremento
                ? Long.MAX_VALUE : Math.max(0L, anterior + incremento);
        productos.put(producto, nueva);
    }

    public synchronized List<Recomendacion> obtener(String usuario) {
        return puntuaciones.getOrDefault(usuario, Map.of()).entrySet().stream()
                .map(entry -> new Recomendacion(entry.getKey(), entry.getValue()))
                .sorted(Comparator.comparingLong(Recomendacion::puntuacion).reversed()
                        .thenComparing(Recomendacion::productoId))
                .toList();
    }
}
