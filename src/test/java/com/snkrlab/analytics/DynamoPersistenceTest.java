package com.snkrlab.analytics;
import java.net.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import software.amazon.awssdk.auth.credentials.*;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.*;
import software.amazon.awssdk.services.dynamodb.model.*;

class DynamoPersistenceTest {
    @Test void persistenciaDeduplicacionYRecuperacionEnOtroProceso() throws Exception {
        Path dir=Path.of(".test-tools/dynamodb").toAbsolutePath();
        assertTrue(Files.exists(dir.resolve("DynamoDBLocal.jar")),"Descargar DynamoDB Local seg?n README");
        int port;
        try(var socket=new java.net.ServerSocket(0)){port=socket.getLocalPort();}
        String javaExe=Path.of(System.getProperty("java.home"),"bin",
            System.getProperty("os.name").startsWith("Windows") ? "java.exe" : "java").toString();
        var process=new ProcessBuilder(javaExe,"-Djava.library.path="+dir.resolve("DynamoDBLocal_lib"),"-jar",
            dir.resolve("DynamoDBLocal.jar").toString(),"-inMemory","-sharedDb","-disableTelemetry","-port",""+port)
            .directory(dir.toFile()).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        String endpoint="http://127.0.0.1:"+port;
        try(var db=client(endpoint)) {
            boolean ready=false;
            for(int i=0;i<100;i++) {
                try {db.listTables();ready=true;break;} catch(Exception e){Thread.sleep(100);}
            }
            assertTrue(ready,"DynamoDB Local no arranc?");
            String table="test-"+UUID.randomUUID();
            db.createTable(CreateTableRequest.builder().tableName(table).billingMode(BillingMode.PAY_PER_REQUEST)
                .keySchema(KeySchemaElement.builder().attributeName("usuarioId").keyType(KeyType.HASH).build(),
                           KeySchemaElement.builder().attributeName("eventoId").keyType(KeyType.RANGE).build())
                .attributeDefinitions(AttributeDefinition.builder().attributeName("usuarioId").attributeType(ScalarAttributeType.S).build(),
                    AttributeDefinition.builder().attributeName("eventoId").attributeType(ScalarAttributeType.S).build()).build());
            var repo=new PerfilRepository(db,table);
            var service=new RecomendacionService(catalogo(),repo);
            var fecha=Instant.now().minusSeconds(60);
            service.registrar("cognito:cliente",1,3,fecha,"topic:0:10");
            service.registrar("cognito:cliente",1,3,fecha,"topic:0:10");
            assertEquals(1,repo.recientes("cognito:cliente",Instant.now()).size());
            repo.guardar("cognito:cliente","viejo",1,99,Instant.now().minus(Duration.ofDays(8)));
            repo.guardar("cognito:cliente","futuro",1,99,Instant.now().plusSeconds(3600));
            assertEquals(1,repo.recientes("cognito:cliente",Instant.now()).size());
            assertEquals(List.of(new RecomendacionService.Recomendacion(2L,21)),service.obtener("cognito:cliente"));
            assertTrue(service.obtener("otro").isEmpty());
            // JVM nueva: sin objetos/cache del servicio escritor.
            var restarted=new ProcessBuilder(javaExe,"-cp",System.getProperty("java.class.path"),
                RestartProbe.class.getName(),endpoint,table).redirectErrorStream(true).start();
            String output=new String(restarted.getInputStream().readAllBytes());
            assertEquals(0,restarted.waitFor(),output);
            assertTrue(output.contains("RECUPERADO"),output);
            assertThrows(ResourceNotFoundException.class,()->new PerfilRepository(db,"no-existe").recientes("u",Instant.now()));
        } finally {process.destroy();if(!process.waitFor(5,java.util.concurrent.TimeUnit.SECONDS)) process.destroyForcibly();}
    }
    static DynamoDbClient client(String endpoint) {
        return DynamoDbClient.builder().region(Region.US_EAST_1).endpointOverride(URI.create(endpoint))
            .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(UUID.randomUUID().toString().replace("-",""),UUID.randomUUID().toString())))
            .overrideConfiguration(c->c.apiCallTimeout(Duration.ofSeconds(2))).build();
    }
    static CatalogoClient catalogo() {
        return new CatalogoClient("http://localhost",new tools.jackson.databind.ObjectMapper()) {
            @Override public Map<Long,Producto> obtener() {return Map.of(1L,new Producto(1,"marca","a"),2L,new Producto(2,"marca","b"));}
        };
    }
    public static class RestartProbe {
        public static void main(String[] args) {
            try(var db=client(args[0])) {
                var service=new RecomendacionService(catalogo(),new PerfilRepository(db,args[1]));
                if(!service.obtener("cognito:cliente").equals(List.of(new RecomendacionService.Recomendacion(2L,21)))) throw new AssertionError();
                System.out.println("RECUPERADO");
            }
        }
    }
}
