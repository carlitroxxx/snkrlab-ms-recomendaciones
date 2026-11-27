# Fase 18 — perfiles en DynamoDB

Base revisada: 658df5b. Java 21, Boot 4.1.1; AWS SDK Java v2 2.31.55.
El POM conserva su versión 0.0.1-SNAPSHOT. Sin cambios de tags ni commits.

## Tabla exacta

Nombre predeterminado: snkrlab-recomendaciones; PAY_PER_REQUEST, sin índices secundarios.

| Atributo | Tipo | Función |
|---|---|---|
| usuarioId | S | Partition key, identidad existente incluido prefijo cognito: |
| eventoId | S | Sort key: topic:partition:offset |
| productoId | N | Producto visitado |
| incremento | N | +1, +3 o -1, reglas existentes |
| fecha | S | Instant ISO-8601 del evento |
| expiresAt | N | TTL en segundos epoch, fecha + siete días |

Cada interacción usa PutItem condicional: repetir una posición Kafka no vuelve
a sumar. Publicaciones iguales con offsets distintos cuentan como eventos distintos;
los productores actuales no entregan ID global. No recrear topics reutilizando offsets
contra esta tabla sin un plan de migración.
Query consistente y paginado recupera el perfil del usuario; se conserva el cálculo
con catálogo actual, ventana, pesos y límite de cuatro recomendaciones. No se materializa
la lista. TTL limpia eventualmente; código siempre filtra expirados y fechas futuras.
Empates de fecha se resuelven según orden de claves; Kafka entre temas tampoco ofrecía
un orden total. Los perfiles anteriores en RAM no se migran: se pueden reconstruir
reprocesando eventos retenidos dentro de la ventana de siete días.

Kafka mantiene temas y ack-mode record. Fallos DynamoDB se propagan y reintentan
sin descartar eventos válidos. Vigilar lag: una caída prolongada bloquea la partición.
Eventos inválidos/anónimos conservan su filtrado. No hay alternativa en memoria.
Se conserva el comportamiento anterior de catálogo no disponible, independiente de DynamoDB.

## Variables

- AWS_REGION: us-east-1 por defecto.
- DYNAMODB_TABLE: snkrlab-recomendaciones por defecto.
- DYNAMODB_ENDPOINT: vacío en AWS; http://localhost:8000 para Local.
- Kafka, Productos y seguridad: variables existentes sin cambios.

Credenciales: cadena predeterminada del SDK; en AWS asignar rol de instancia/ejecución.
No incorporar claves en código ni imágenes. Para Local usar valores ficticios temporales
en el entorno del proceso. El servicio nunca crea la tabla automáticamente.

## AWS: comandos para el operador (no ejecutados)

Con AWS CLI autenticada mediante perfil o rol autorizado:

```sh
aws dynamodb create-table --region us-east-1 --table-name snkrlab-recomendaciones --billing-mode PAY_PER_REQUEST --attribute-definitions AttributeName=usuarioId,AttributeType=S AttributeName=eventoId,AttributeType=S --key-schema AttributeName=usuarioId,KeyType=HASH AttributeName=eventoId,KeyType=RANGE
aws dynamodb wait table-exists --region us-east-1 --table-name snkrlab-recomendaciones
aws dynamodb update-time-to-live --region us-east-1 --table-name snkrlab-recomendaciones --time-to-live-specification Enabled=true,AttributeName=expiresAt
```

Rol de aplicación: dynamodb:PutItem y dynamodb:Query, restringidos a
arn:aws:dynamodb:REGION:ACCOUNT:table/TABLE. Los permisos de creación/TTL son del
operador. Configurar región/tabla, omitir endpoint y desplegar el JAR/imagen por
el procedimiento existente. Mantener acceso de red a DynamoDB.

## Local (PowerShell, desde este repositorio)

```powershell
New-Item -ItemType Directory -Force .test-tools | Out-Null
Invoke-WebRequest https://s3.us-west-2.amazonaws.com/dynamodb-local/dynamodb_local_latest.zip -OutFile .test-tools/dynamodb.zip
Expand-Archive .test-tools/dynamodb.zip .test-tools/dynamodb -Force
New-Item -ItemType Directory -Force .test-tools/local-data | Out-Null
java "-Djava.library.path=.test-tools/dynamodb/DynamoDBLocal_lib" -jar .test-tools/dynamodb/DynamoDBLocal.jar -sharedDb -disableTelemetry -dbPath .test-tools/local-data -port 8000
```

Otra terminal, mismas rutas:

```powershell
$env:AWS_ACCESS_KEY_ID = [guid]::NewGuid().ToString('N')
$env:AWS_SECRET_ACCESS_KEY = [guid]::NewGuid().ToString('N')
$env:AWS_REGION = 'us-east-1'
$env:DYNAMODB_TABLE = 'snkrlab-recomendaciones-local'
$env:DYNAMODB_ENDPOINT = 'http://localhost:8000'
aws dynamodb create-table --endpoint-url $env:DYNAMODB_ENDPOINT --region $env:AWS_REGION --table-name $env:DYNAMODB_TABLE --billing-mode PAY_PER_REQUEST --attribute-definitions AttributeName=usuarioId,AttributeType=S AttributeName=eventoId,AttributeType=S --key-schema AttributeName=usuarioId,KeyType=HASH AttributeName=eventoId,KeyType=RANGE
mvn package
# Cargar también variables existentes de seguridad, Kafka y Productos.
java -jar target/snkrlab-ms-recomendaciones-0.0.1-SNAPSHOT.jar
```

El directorio local-data es persistente: no borrarlo. En Docker usar dirección DNS
de DynamoDB o host.docker.internal:8000 si corre en el host; no localhost del contenedor.
No se modificó Compose global ni otro servicio.

## Pruebas

Con DynamoDB Local descargado en .test-tools/dynamodb: `mvn test`.
Empaquetar sin repetir pruebas: `mvn package -DskipTests`.
La prueba inicia/detiene su propia instancia en memoria, puerto efímero y tabla UUID.
Verifica escritura, repetición del evento, ventana temporal, aislamiento por usuario
y recuperación de recomendaciones desde otra JVM sin caché previa. No usa bases,
Kafka ni catálogo existentes. Las pruebas unitarias verifican propagación de errores
e identidad del evento. No sustituye validación IAM/TTL gestionado ni pruebas Kafka
de reconexión en el despliegue.

Fuentes oficiales:
- https://docs.aws.amazon.com/amazondynamodb/latest/developerguide/ProgrammingWithJava.html
- https://docs.aws.amazon.com/amazondynamodb/latest/developerguide/DynamoDBLocal.DownloadingAndRunning.html
- https://docs.aws.amazon.com/amazondynamodb/latest/developerguide/DynamoDBLocal.UsageNotes.html

Validación local realizada: Maven package completado, cuatro pruebas aprobadas,
sin errores ni omisiones. Se usó JDK 25 con compilación release 21; queda pendiente
validar el arranque con el runtime Java 21 del despliegue. La recuperación se probó
con el repositorio y servicio reales desde otra JVM, sin arrancar el contexto completo
de Spring ni conectarse a Cognito/Kafka. El endpoint y SecurityConfig no se modificaron.
El build genera artefactos en target (este repositorio ya versiona parte de target).
