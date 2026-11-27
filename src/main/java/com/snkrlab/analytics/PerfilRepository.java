package com.snkrlab.analytics;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Repository;
import org.springframework.beans.factory.annotation.Value;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.*;

@Repository
public class PerfilRepository {
    public record Interaccion(long producto,int incremento,Instant fecha) {}
    private final DynamoDbClient db;
    private final String tabla;
    public PerfilRepository(DynamoDbClient db,@Value("${app.dynamodb.table}") String tabla) {this.db=db;this.tabla=tabla;}
    public void guardar(String usuario,String evento,long producto,int incremento,Instant fecha) {
        var item=Map.of("usuarioId",s(usuario),"eventoId",s(evento),"productoId",n(producto),
            "incremento",n(incremento),"fecha",s(fecha.toString()),"expiresAt",n(fecha.plus(Duration.ofDays(7)).getEpochSecond()));
        try {
            db.putItem(PutItemRequest.builder().tableName(tabla).item(item)
                .conditionExpression("attribute_not_exists(usuarioId) AND attribute_not_exists(eventoId)").build());
        } catch (ConditionalCheckFailedException duplicado) {
            // El mismo registro Kafka ya fue aplicado; ninguna otra excepción se oculta.
        }
    }
    public List<Interaccion> recientes(String usuario,Instant ahora) {
        var result=new ArrayList<Interaccion>();
        var request=QueryRequest.builder().tableName(tabla).consistentRead(true)
            .keyConditionExpression("usuarioId = :u").expressionAttributeValues(Map.of(":u",s(usuario))).build();
        for (var page:db.queryPaginator(request)) for (var item:page.items()) {
            Instant fecha=Instant.parse(item.get("fecha").s());
            // TTL no elimina inmediatamente: la ventana siempre se aplica al leer.
            if (fecha.isAfter(ahora.minus(Duration.ofDays(7))) && !fecha.isAfter(ahora))
                result.add(new Interaccion(Long.parseLong(item.get("productoId").n()),Integer.parseInt(item.get("incremento").n()),fecha));
        }
        return result;
    }
    private static AttributeValue s(String v) {return AttributeValue.builder().s(v).build();}
    private static AttributeValue n(long v) {return AttributeValue.builder().n(Long.toString(v)).build();}
}
