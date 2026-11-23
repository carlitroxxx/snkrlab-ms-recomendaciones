package com.snkrlab.analytics;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.stereotype.Service;

@Service
public class RecomendacionService {
    private static final Duration VENTANA = Duration.ofDays(7);
    private final Map<String, List<Interaccion>> historial = new HashMap<>();
    private final CatalogoClient catalogo;
    private record Interaccion(long producto, int incremento, Instant fecha) {}
    public record Recomendacion(Long productoId, long puntuacion) {}

    public RecomendacionService(CatalogoClient catalogo) {
        this.catalogo = catalogo;
    }

    public synchronized void registrar(String usuario, long producto, int incremento, Instant fecha) {
        Instant ahora = Instant.now();
        purgar(ahora);
        // No permitir que fechas futuras prolonguen artificialmente el interes.
        if (!fecha.isAfter(ahora.minus(VENTANA)) || fecha.isAfter(ahora)) return;
        historial.computeIfAbsent(usuario, key -> new ArrayList<>())
                .add(new Interaccion(producto, incremento, fecha));
    }

    private void purgar(Instant ahora) {
        Instant limite = ahora.minus(VENTANA);
        historial.values().forEach(eventos -> eventos.removeIf(e -> !e.fecha().isAfter(limite)));
        historial.values().removeIf(List::isEmpty);
    }

    private synchronized List<Interaccion> recientes(String usuario, Instant ahora) {
        purgar(ahora);
        return new ArrayList<>(historial.getOrDefault(usuario, List.of()));
    }

    public List<Recomendacion> obtener(String usuario) {
        Instant ahora = Instant.now();
        List<Interaccion> eventos = recientes(usuario, ahora);
        if (eventos.isEmpty()) return List.of();
        // HTTP fuera del bloqueo: una caida de Productos no bloquea el consumidor.
        Map<Long, CatalogoClient.Producto> productos = catalogo.obtener();
        if (productos.isEmpty()) return List.of();

        eventos.sort(Comparator.comparing(Interaccion::fecha));
        Map<Long, Long> interes = new HashMap<>();
        Map<Long, Instant> ultima = new HashMap<>();
        for (Interaccion evento : eventos) {
            long anterior = interes.getOrDefault(evento.producto(), 0L);
            interes.put(evento.producto(), Math.max(0L, anterior + evento.incremento()));
            ultima.put(evento.producto(), evento.fecha());
        }

        Map<Long, Long> candidatos = new HashMap<>();
        for (var fuente : interes.entrySet()) {
            var origen = productos.get(fuente.getKey());
            if (origen == null || fuente.getValue() == 0) continue;
            long dias = ChronoUnit.DAYS.between(ultima.get(fuente.getKey()), ahora);
            long pesoReciente = Math.max(1L, 7L - dias);
            for (var candidato : productos.values()) {
                if (interes.containsKey(candidato.id())) continue;
                boolean marca = !origen.marca().isBlank() && origen.marca().equals(candidato.marca());
                boolean modelo = !origen.modelo().isBlank() && origen.modelo().equals(candidato.modelo());
                int similitud = (marca ? 1 : 0) + (modelo ? 2 : 0);
                if (similitud == 0) continue;
                candidatos.merge(candidato.id(), fuente.getValue() * pesoReciente * similitud, Long::sum);
            }
        }
        return candidatos.entrySet().stream()
                .map(e -> new Recomendacion(e.getKey(), e.getValue()))
                .sorted(Comparator.comparingLong(Recomendacion::puntuacion).reversed()
                        .thenComparing(Recomendacion::productoId))
                .limit(4).toList();
    }
}