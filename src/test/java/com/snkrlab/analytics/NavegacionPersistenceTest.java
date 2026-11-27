package com.snkrlab.analytics;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.time.*;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import tools.jackson.databind.ObjectMapper;
class NavegacionPersistenceTest {
    @Test void consumidorPropagaFalloConIdentidadKafka() {
        var service=mock(RecomendacionService.class);
        var fecha=Instant.now().minusSeconds(60);
        doThrow(new IllegalStateException("db")).when(service).registrar("u",1,3,fecha,"snkrlab-carrito-eventos:2:19");
        String json=new ObjectMapper().writeValueAsString(java.util.Map.of(
            "usuarioId","u","productoId",1,"tipo","PRODUCTO_AGREGADO_CARRITO","fechaHora",fecha.toString()));
        assertThrows(IllegalStateException.class,()->new NavegacionConsumer(new ObjectMapper(),service)
            .consumir(new ConsumerRecord<>("snkrlab-carrito-eventos",2,19,"u",json)));
    }
    @Test void ventanaNoPersisteFuturoNiExpirado() {
        var repo=mock(PerfilRepository.class);var service=new RecomendacionService(mock(CatalogoClient.class),repo);
        service.registrar("u",1,1,Instant.now().plusSeconds(60),"f");
        service.registrar("u",1,1,Instant.now().minus(Duration.ofDays(8)),"v");
        verifyNoInteractions(repo);
    }
    @Test void erroresDeLecturaNoSonRecomendacionesVacias() {
        var repo=mock(PerfilRepository.class);
        when(repo.recientes(eq("u"),any())).thenThrow(new IllegalStateException("db"));
        assertThrows(IllegalStateException.class,()->new RecomendacionService(mock(CatalogoClient.class),repo).obtener("u"));
    }
}
