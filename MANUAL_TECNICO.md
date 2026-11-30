# Manual técnico — ms04: Órdenes

## 1. Descripción general

**ms04** es el microservicio del dominio Trading de **Acciones UD** que recibe órdenes de compra y venta, calcula su previsualización, coordina la reserva de recursos y gobierna su ciclo de vida. Conserva las órdenes, las ejecuciones reportadas y un historial inmutable de cambios de estado.

Sus responsabilidades son:

- Previsualizar importe, comisión, disponibilidad de recursos y condiciones del mercado.
- Crear órdenes MARKET, LIMIT, STOP_LOSS y TAKE_PROFIT con idempotencia por usuario.
- Reservar fondos o acciones en ms06 y publicar órdenes listas para ms05.
- Mantener órdenes en cola fuera de horario y liberarlas cuando el mercado está abierto.
- Gestionar revisión por cambios de calendario, reconfirmación, vencimiento y cancelación.
- Incorporar ejecuciones parciales, resultados del bróker y órdenes firmadas por comisionistas.
- Proporcionar consultas paginadas, detalle e historial de transiciones por propietario.

La interacción con el bróker corresponde a ms05 y la liquidación de fondos a ms06. ms04 coordina esos componentes mediante llamadas HTTP y eventos; no mantiene saldos ni realiza directamente operaciones en Alpaca.

## 2. Tecnologías y arquitectura interna

### 2.1. Stack

| Tecnología | Uso |
|---|---|
| Java 17 y Spring Boot 4.1.1 | Aplicación y configuración |
| Maven Wrapper | Compilación, pruebas y empaquetado JAR |
| Spring MVC y Jakarta Validation | API y validación de entradas |
| Spring Data JPA y JDBC | Persistencia y consultas de saga |
| PostgreSQL y Flyway | Base de órdenes, historial y migraciones |
| Spring AMQP y RabbitMQ | Eventos en el vhost `/critico` |
| Spring RestClient | Adaptadores HTTP de ms02, ms03, ms05 y ms06 |
| Springdoc 3.1.1 y Actuator | OpenAPI, Swagger UI y salud |
| Checkstyle, PMD y JaCoCo | Análisis estático y cobertura |
| JUnit, H2 y Testcontainers PostgreSQL | Pruebas unitarias e integración |

Las versiones y plugins están declarados en [pom.xml](pom.xml).

### 2.2. Organización y patrones

El paquete base es `co.edu.udistrital.accionesud.ordenes`.

| Ruta | Responsabilidad |
|---|---|
| [src/main/java/co/edu/udistrital/accionesud/ordenes/dominio](src/main/java/co/edu/udistrital/accionesud/ordenes/dominio) | Agregado orden, valores, estados y transiciones |
| [src/main/java/co/edu/udistrital/accionesud/ordenes/orden/estado](src/main/java/co/edu/udistrital/accionesud/ordenes/orden/estado) | Implementaciones del patrón State y registro de estados |
| [src/main/java/co/edu/udistrital/accionesud/ordenes/orden/validacion](src/main/java/co/edu/udistrital/accionesud/ordenes/orden/validacion) | Cadena de reglas y contexto sin efectos secundarios |
| [src/main/java/co/edu/udistrital/accionesud/ordenes/servicio](src/main/java/co/edu/udistrital/accionesud/ordenes/servicio) | Previsualización, saga, consultas, revisión, firma y vencimiento |
| [src/main/java/co/edu/udistrital/accionesud/ordenes/clientes](src/main/java/co/edu/udistrital/accionesud/ordenes/clientes) | Interfaces y adaptadores HTTP |
| [src/main/java/co/edu/udistrital/accionesud/ordenes/eventos](src/main/java/co/edu/udistrital/accionesud/ordenes/eventos) | Sobres, outbox, consumo e idempotencia |
| [src/main/java/co/edu/udistrital/accionesud/ordenes/repositorio](src/main/java/co/edu/udistrital/accionesud/ordenes/repositorio) | Repositorios JPA/JDBC de órdenes y saga |
| [src/main/java/co/edu/udistrital/accionesud/ordenes/web](src/main/java/co/edu/udistrital/accionesud/ordenes/web) | Controladores, DTO, identidad y errores |
| [src/main/java/co/edu/udistrital/accionesud/ordenes/config](src/main/java/co/edu/udistrital/accionesud/ordenes/config) | Fuentes de datos, reloj y OpenAPI |
| [src/main/resources](src/main/resources) | Propiedades y migraciones |
| [src/test](src/test), [postman](postman) | Pruebas y colección de integración |
| [config](config), [.github/workflows](.github/workflows) | Reglas de calidad y automatización |

Se emplean separación de dominio e infraestructura, inyección de dependencias y adaptadores por interfaces. La validación se organiza como cadena que devuelve el primer rechazo. Los cambios de estado pasan por el agregado y su registro de estados, con precondiciones explícitas para cancelación y tratamiento del remanente.

La **saga orquestada** guarda su progreso en PostgreSQL. Las llamadas HTTP se ejecutan fuera de las transacciones locales; cada paso persiste su resultado. El **outbox transaccional** vincula cambios y eventos, y el **inbox** deduplica los eventos aplicados. Las órdenes firmadas utilizan un tratamiento específico idempotente por identificador de orden.

```mermaid
flowchart LR
    C[Cliente] --> G[inf01: identidad validada]
    G --> A[API ms04]
    A --> S[Servicios y agregado Orden]
    S --> D[(db01: bd_ordenes)]
    A --> R[(db02: lecturas)]
    S --> M[ms02: catálogo y calendario]
    S --> P[ms03: precios]
    S --> F[ms06: recursos y comisiones]
    S --> E[ms05: estado y cancelación]
    D --> O[Publicador outbox]
    O --> Q[inf02: RabbitMQ]
    Q --> I[Consumidor ms04]
    I --> S
    X[ms12: firma] --> Q
```

## 3. Configuración e instalación

### 3.1. Prerrequisitos y puertos

Se requiere JDK 17, acceso a dependencias Maven y PostgreSQL con la base `bd_ordenes`. La URL de db02 es obligatoria al construir las fuentes de datos. En local puede apuntar a la misma instancia del primario, con pools separados; en despliegue se configura la réplica para lecturas.

RabbitMQ proporciona exchange, cola y bindings de integración. La previsualización y creación requieren ms02, ms03 y ms06 disponibles o dobles de prueba compatibles. La cancelación de órdenes enviadas requiere ms05. Las pruebas de integración Java utilizan Docker mediante Testcontainers.

| Servicio | Puerto predeterminado |
|---|---|
| ms04 HTTP | `8080`; modificable mediante `SERVER_PORT` |
| PostgreSQL | `5432`, según URL |
| RabbitMQ | `5672` |
| ms02 / ms03 / ms05 / ms06 | `8000` / `8080` / `8000` / `8080` en la red de servicios |
| Comprobación CD del host | `8104` |

### 3.2. Variables de entorno

| Variable | Predeterminado / función |
|---|---|
| `JDBC_DATABASE_URL` | `jdbc:postgresql://localhost:5432/bd_ordenes` |
| `POSTGRES_USER`, `POSTGRES_PASSWORD` | Usuario `ms04`, contraseña vacía |
| `DB02_JDBC_DATABASE_URL` | Sin valor; obligatorio para construir el datasource de lecturas |
| `DB02_POSTGRES_USER`, `DB02_POSTGRES_PASSWORD` | Credenciales de db02; sin valor predeterminado operativo |
| `RABBITMQ_HOST`, `RABBITMQ_PORT` | `localhost`, `5672` |
| `RABBITMQ_USER`, `RABBITMQ_PASSWORD` | Usuario `ms04`, contraseña vacía |
| `MS04_EVENTOS_COLA`, `MS04_EVENTOS_CONSUMIR` | `ms04.eventos`, `true` |
| `MS04_OUTBOX_HABILITADO` | `true` |
| `MS04_OUTBOX_INTERVALO`, `MS04_OUTBOX_LOTE` | `500ms`, `100` |
| `MS04_OUTBOX_ESPERA_CONFIRMACION` | `5s` |
| `MS02_URL` | `http://ms02:8000` |
| `MS03_URL` | `http://ms03:8080` |
| `MS05_URL` | `http://ms05:8000` |
| `MS05_INTERNAL_TOKEN` | Token para cabecera `X-Internal-Token` de ms05 |
| `MS06_URL` | `http://ms06:8080` |
| `MS04_MARGEN_MERCADO` | `0.02`; margen adicional de reserva en compras MARKET |
| `MS04_SAGA_INTENTOS` | `5`; máximo de intentos de reserva ante indisponibilidad |
| `MS04_SAGA_PROGRAMADA`, `MS04_SAGA_INTERVALO` | `true`, `5s` |
| `MS04_VENCIMIENTO_DIAS_HABILES` | `2` |
| `MS04_VENCIMIENTO_ZONA` | `America/New_York` |
| `MS04_VENCIMIENTO_CRON` | `0 0 0 * * *`; medianoche |

Los clientes HTTP utilizan la propiedad Spring `ms04.clientes.timeout`, con valor por defecto `4s` para conexión y lectura. Puede suministrarse mediante argumentos de arranque o configuración Spring. Los secretos deben proceder del entorno seguro, sin incluir valores en el repositorio.

Hibernate valida el esquema (`ddl-auto=validate`), Flyway aplica migraciones y `open-in-view` está deshabilitado. El enrutador envía las transacciones `readOnly` a db02 y las demás a db01. No existe conmutación automática a db01 si db02 falla.

### 3.3. Ejecución local

Desde la raíz, ejemplo PowerShell con PostgreSQL preparado y credenciales suministradas en variables de la sesión:

```powershell
$env:JDBC_DATABASE_URL = 'jdbc:postgresql://localhost:5432/bd_ordenes'
$env:POSTGRES_USER = 'ms04'
$env:POSTGRES_PASSWORD = $env:MS04_LOCAL_DB_PASSWORD
$env:DB02_JDBC_DATABASE_URL = $env:JDBC_DATABASE_URL
$env:DB02_POSTGRES_USER = $env:POSTGRES_USER
$env:DB02_POSTGRES_PASSWORD = $env:POSTGRES_PASSWORD
$env:MS02_URL = 'http://localhost:8000'
$env:MS03_URL = 'http://localhost:8113'
$env:MS05_URL = 'http://localhost:8005'
$env:MS06_URL = 'http://localhost:8086'
.\mvnw.cmd spring-boot:run
```

Los puertos de los servicios locales son ejemplos y deben corresponder a las instancias utilizadas. RabbitMQ necesita el vhost `/critico`, credenciales, exchange y cola configurados. Para inspección aislada sin mensajería ni tareas automáticas se pueden definir `MS04_EVENTOS_CONSUMIR=false`, `MS04_OUTBOX_HABILITADO=false` y `MS04_SAGA_PROGRAMADA=false`. Los eventos creados permanecen en outbox hasta habilitar su publicación; los flujos distribuidos requieren las dependencias correspondientes.

```powershell
.\mvnw.cmd -B package
java -jar target/ms04-ordenes-0.0.1-SNAPSHOT.jar
curl.exe -f http://localhost:8080/actuator/health
curl.exe -f http://localhost:8080/docs/openapi.json
```

### 3.4. Docker

El [Dockerfile](Dockerfile) compila con Temurin 17 JDK y ejecuta con Temurin 17 JRE, usuario UID 1001 y `MaxRAMPercentage=75`. El empaquetado de la imagen omite las pruebas; la calidad se verifica por separado.

```powershell
docker build -t acciones-ud/ms04:local .
docker run -d --name ms04 -p 127.0.0.1:8080:8080 --env-file <archivo-env-seguro> acciones-ud/ms04:local
docker logs --tail 100 ms04
```

Las URL del archivo de entorno deben ser accesibles desde el contenedor. Usar nombres DNS en una red Docker compartida o `host.docker.internal` para acceder al host con Docker Desktop. El Compose de operación pertenece a inf04; `localhost` dentro del contenedor identifica al propio contenedor.

## 4. Funcionamiento y persistencia

### 4.1. Previsualización y reglas

La previsualización valida el tipo, consulta que la acción esté habilitada en ms02 y obtiene estado del mercado y precio de referencia de ms03. ms06 calcula la comisión y comprueba saldo o acciones. Los importes se manejan con `BigDecimal`; los totales monetarios se redondean a dos decimales con `HALF_UP`.

| Tipo | Precio y reglas |
|---|---|
| `MARKET` | Última cotización como referencia; compra reserva total más margen configurable |
| `LIMIT` | Exige `precioLimite`; admite compra y venta |
| `STOP_LOSS` | Solo venta; exige `precioStop` inferior al precio actual |
| `TAKE_PROFIT` | Solo venta; exige `precioLimite` superior al precio actual |

La API acepta de 1 a 100 000 acciones enteras por solicitud. Los precios de entrada positivos tienen un máximo de dos decimales; el ticker comienza por letra y admite hasta diez caracteres con letras, dígitos y punto. Los campos de precio deben ser coherentes con el tipo de orden.

La creación pública exige rol `INVERSIONISTA` y estado `ACTIVO` provenientes del gateway. La confirmación comprueba recursos suficientes y exige `confirmarEncolado=true` si el mercado está cerrado. La cadena incluye reglas de usuario, límite diario y doble autorización; el contexto utilizado en la confirmación considera el usuario validado en HTTP, el límite permitido y la doble autorización no requerida. Por tanto, este flujo aplica las condiciones efectivamente suministradas al contexto, sin consultar preferencias de límite o autorización en ms01.

### 4.2. Creación, reserva y envío

`Idempotency-Key` es opcional. Si existe una orden del usuario con la misma clave normalizada, se devuelve esa orden antes de volver a calcular la solicitud. El índice único por usuario y clave refuerza la unicidad; la clave no representa una comparación del contenido del cuerpo.

La orden nace `PENDIENTE`, con vigencia `DIA`, estimación y comisión, historial inicial y `OrdenCreada`. Se crea un paso de saga `RESERVAR`. La reserva de ms06 se solicita inmediatamente, incluso cuando la orden está en cola: se aparta saldo en compras y cantidad de acciones en ventas.

Si la reserva se confirma y la orden puede enviarse, pasa a `ENVIADA` y se guarda `OrdenLista` en la misma transacción. ms05 realiza la ejecución externa. Si está en cola, conserva la reserva y espera. La idempotencia de la reserva distribuida depende del `ordenId` enviado a ms06.

```mermaid
sequenceDiagram
    participant C as Cliente
    participant O as ms04
    participant F as ms06
    participant D as PostgreSQL
    participant Q as RabbitMQ
    participant E as ms05
    C->>O: Confirmar orden e Idempotency-Key
    O->>D: Orden, historial, saga y outbox
    O->>F: Reservar fondos o acciones por ordenId
    F-->>O: reservaId
    alt Mercado abierto y orden fuera de cola
        O->>D: ENVIADA y OrdenLista
        O->>Q: Publicar outbox con confirmación
        Q->>E: OrdenLista
        E->>Q: Ejecución o rechazo
        Q->>O: Resultado
        O->>D: Inbox, ejecución y transición
    else Mercado cerrado
        O->>D: Conservar orden en cola con reserva
    end
```

Los fallos transitorios al reservar se registran en la saga y se reintentan. Al alcanzar el máximo configurado, la orden pasa a `RECHAZADA` y la saga termina. Un rechazo explícito de recursos de ms06 también produce rechazo de la orden.

### 4.3. Cola, revisión y vencimiento

**Encolada** es una condición almacenada en su tabla, no un estado independiente. El programador, por defecto cada cinco segundos, revisa las órdenes liberables y consulta nuevamente ms02 antes de enviarlas. `MercadoAbierto` adelanta su procesamiento. Si el mercado sigue cerrado, se reprograma para la próxima apertura o para una comprobación posterior.

`HorarioMercadoCambiado` lleva a `EN_REVISION` las órdenes pendientes seleccionadas desde la cola de ese mercado. Mantienen los recursos reservados y dejan de liberarse automáticamente. El propietario puede cancelar o reconfirmar. Reconfirmar devuelve a `PENDIENTE`, consulta el horario vigente y conserva la reserva y el vencimiento original.

El plazo de encolado se calcula con zona y feriados cerrados de ms02, descontando fines de semana. Ante fallo del calendario, utiliza la zona por defecto y únicamente fines de semana. La limpieza programada a medianoche procesa las órdenes pendientes vencidas, las lleva a `EXPIRADA`, termina su saga y publica `OrdenCancelada` con motivo `VENCIMIENTO`. También intenta liberar sincrónicamente su reserva; el evento permite a ms06 ejecutar la liberación. La selección de vencimiento se aplica a órdenes `PENDIENTE`; conservar `expiraEn` no implica que todos los demás estados se procesen por esa limpieza.

### 4.4. Ejecuciones, cancelación y firma

- Una primera ejecución lleva de `ENVIADA` a `EN_EJECUCION`. La ejecución total lleva después a `EJECUTADA`; las parciales se acumulan como registros de ejecución.
- Un rechazo del bróker lleva a `RECHAZADA`, o `FALLIDA` si su origen es envío. Si ya existe ejecución parcial, se cancela el remanente conservando lo ejecutado.
- Para cancelar órdenes pendientes o en revisión, ms04 registra la cancelación y solicita liberar la reserva.
- Para `ENVIADA` o `EN_EJECUCION`, consulta el estado externo y solicita cancelación a ms05. No marca cancelada hasta recibir confirmación. Una cancelación aún pendiente responde HTTP `202`; la confirmada responde `200`. Si la orden está completamente ejecutada, rechaza la cancelación.
- `CancelacionBrokerConfirmada` permite completar la cancelación de forma asíncrona. Las ejecuciones tardías de una orden cancelada se registran sin reabrirla.
- `OrdenFirmada` de ms12 crea la orden del cliente con el identificador del evento y su comisionista, registra `FIRMADA_COMISIONISTA` y continúa la misma saga. Las reglas de quién puede firmar por un cliente pertenecen a ms12. Un rechazo de negocio también queda persistido con su motivo.

Los estados definidos son `PENDIENTE`, `FIRMADA_COMISIONISTA`, `ENVIADA`, `EN_EJECUCION`, `EJECUTADA`, `CANCELADA`, `RECHAZADA`, `EXPIRADA`, `EN_REVISION`, `FALLIDA` y `DETENIDA`. Las transiciones dependen de su matriz y precondiciones; la lista no implica que todo estado tenga una operación HTTP propia.

### 4.5. Persistencia y lecturas

| Tabla | Datos |
|---|---|
| `orden` | Propietario, comisionista, activo, mercado, tipo/lado, cantidad, precios, estimaciones, reserva, vencimiento y versión |
| `transicion_estado` | Secuencia por orden, estado anterior/nuevo, actor, motivo e instante |
| `orden_encolada` | Confirmación, mercado, próxima liberación y fecha de liberación |
| `saga_orden`, `paso_saga` | Paso, intentos, último error y actualización |
| `ejecucion_orden` | Cantidad, precio, identificador externo, fecha y `event_id` único |
| `outbox` | Payload JSONB, agregado, tipo y fechas de creación/publicación |
| `inbox` | Identidad del evento recibido y procesamiento |
| Catálogos | Estados, tipos, lados y vigencias |

Flyway aplica las migraciones de [db/migration](src/main/resources/db/migration). El historial es append-only: un trigger PostgreSQL rechaza UPDATE y DELETE, y existe unicidad `(orden_id, numero)`. El agregado utiliza versión para concurrencia y las operaciones sensibles también emplean bloqueos pesimistas.

Las consultas de historial, pendientes, detalle y estados se ejecutan en transacciones de solo lectura y se enrutan a db02. Las respuestas inmediatas posteriores a una escritura se reconstruyen en db01. La réplica puede presentar retraso respecto al primario; su sincronización y disponibilidad se administran fuera de este repositorio.

## 5. Comunicación e integraciones

### 5.1. API HTTP implementada

Las rutas directas se publican bajo `/api` en inf01. OpenAPI está en `/docs/openapi.json` y Swagger UI en `/docs/`. Referencias: [contratos.md](contratos.md) y [docs/endpoints](docs/endpoints); las rutas siguientes corresponden a los controladores presentes.

| Método | Ruta | Uso |
|---|---|---|
| POST | `/ordenes/previsualizar` | Valor, comisión, recursos y avisos sin persistir la orden |
| POST | `/ordenes` | Crear; acepta `Idempotency-Key`, responde `201` |
| GET | `/ordenes/capacidad` | Cantidad comprable/vendible por ticker, tipo y precio límite |
| GET | `/ordenes` | Historial con filtros y paginación |
| GET | `/ordenes/pendientes` | Hasta cien órdenes abiertas del usuario |
| GET | `/ordenes/{id}` | Detalle propio y agregados de ejecución |
| GET | `/ordenes/{id}/estados` | Historial secuencial propio |
| POST | `/ordenes/{id}/reconfirmar` | Reprogramar orden en revisión |
| POST | `/ordenes/{id}/cancelar` | Cancelar o solicitar cancelación confirmada con ms05 |
| POST | `/interno/ordenes/previsualizar` | Previsualizar para cliente indicado por ms12 |
| GET | `/interno/ordenes?ids=...` | Órdenes por identificador, hasta doscientos, con dueño y comisionista |
| GET | `/actuator/health` | Salud del servicio |

El historial admite `estado`, `ticker`, `tipoOrden`, `lado`, `desde`, `hasta`, `page` y `size`. La página inicia en cero, su tamaño predeterminado es veinte y el máximo cien; el orden es descendente por creación e identificador.

Ejemplo de cuerpo de compra límite:

```json
{
  "ticker": "AAPL",
  "lado": "COMPRA",
  "tipo": "LIMIT",
  "cantidad": 10,
  "precioLimite": 228.50,
  "confirmarEncolado": true
}
```

### 5.2. Dependencias síncronas

| Componente | Interfaces | Propósito |
|---|---|---|
| ms02 | `GET /acciones/{ticker}` | Habilitación y mercado del activo |
| ms02 | `GET /mercados/{codigo}/estado`, `/calendario` | Apertura, próxima sesión y vencimiento |
| ms03 | `GET /cotizaciones/{ticker}` | Precio de referencia |
| ms06 | `POST /interno/comisiones/calcular` | Comisión de la estimación |
| ms06 | `POST /interno/fondos/validar` | Saldo o acciones disponibles |
| ms06 | `POST /interno/reservas`, `DELETE /interno/reservas/{id}` | Reserva y compensación |
| ms05 | `GET /interno/ordenes/{id}/estado-externo` | Estado real previo a cancelación |
| ms05 | `POST /interno/ordenes/{id}/cancelar` | Cancelación externa; cabecera `X-Internal-Token` |
| ms12 → ms04 | Endpoints internos de previsualización y consulta | Flujo de órdenes de comisionista |

### 5.3. Eventos

Todos los eventos propios se escriben en outbox y se publican al exchange `acciones.eventos`, vhost `/critico`, routing key igual al tipo. El sobre JSON incluye `eventId`, `tipo`, `version`, `productor` y `ocurridoEn`.

| Dirección | Evento | Efecto / datos principales |
|---|---|---|
| Publica | `OrdenCreada` | Propietario, comisionista, mercado, tipo/lado, cantidad, precios y estimaciones, condición encolada |
| Publica | `OrdenLista` | Datos de ejecución, `reservaId`, `clientOrderId` igual al identificador de orden |
| Publica | `OrdenEstadoCambiado` | Orden, propietario, estados, actor, identificador y motivo |
| Publica | `OrdenCancelada` | Reserva, cantidades ejecutada/pendiente y motivo `USUARIO` o `VENCIMIENTO` |
| Consume | `OrdenEjecucionParcial`, `OrdenEjecutada` | Registrar ejecuciones y actualizar estado |
| Consume | `OrdenRechazada` | Rechazo, fallo de envío o cancelación de remanente |
| Consume | `CancelacionBrokerConfirmada` | Completar cancelación y conservar ejecución |
| Consume | `MercadoAbierto` | Adelantar la liberación de la cola del mercado |
| Consume | `HorarioMercadoCambiado` | Poner en revisión las órdenes seleccionadas de su cola |
| Consume | `OrdenFirmada` | Registrar firma y orden del cliente, continuar saga |

La publicación usa mensajes persistentes y confirmaciones antes de marcar `publicado_en`; los lotes pendientes se toman con bloqueo y `SKIP LOCKED`. La entrega es **al menos una vez** y puede repetirse tras fallos; los consumidores deben deduplicar por `eventId`.

La cola configurada es `ms04.eventos`. Los eventos aplicados por el servicio de ejecuciones usan inbox transaccional. `OrdenFirmada` se procesa fuera de esa transacción porque llama a otros servicios, y se deduplica por `ordenId`. Los tipos sin rama implementada se registran en inbox y se ignoran; la restricción de nuevas órdenes públicas procede de las cabeceras de identidad, no de una proyección local de usuarios.

Los eventos de creación y lista usan moneda USD, vigencia `DIA` en el flujo de alta y `expiraEn: null` en su payload; el vencimiento local de cola se conserva en la orden y se expone en sus consultas. La infraestructura establece bindings, permisos, DLQ y distribución hacia componentes de soporte.

## 6. Seguridad y tolerancia a fallos

### 6.1. Identidad y acceso

No se incluye Spring Security en el stack de ejecución. La identidad pública se toma de `X-Usuario-Id`, `X-Usuario-Roles` y `X-Usuario-Estado`, establecidos por inf01 después de validar el JWT con ms01. El resolutor exige un UUID válido; la creación requiere `INVERSIONISTA` y `ACTIVO`.

Las consultas y modificaciones propias filtran por identificador de usuario y orden, devolviendo `404` si no corresponde al propietario. Las rutas internas no exigen JWT en ms04 y aceptan la identidad del cliente indicada por el servicio llamante. Su protección depende del aislamiento backend y del bloqueo de publicación en el gateway. El puerto directo y las cabeceras de identidad deben quedar bajo control de infraestructura confiable.

Las llamadas a ms05 incorporan `X-Internal-Token` si está configurado. Los demás clientes se comunican por la red backend. Las validaciones de DTO, reglas de dominio, claves únicas y restricciones PostgreSQL refuerzan coherencia de entradas y transiciones. La idempotencia permite reintentar reservas y recibir eventos repetidos sin crear deliberadamente una nueva orden por cada entrega.

### 6.2. Errores y recuperación

El advice HTTP utiliza RFC 9457, `application/problem+json`, y conserva `mensaje` como equivalente de `detail`. Los rechazos incluyen `codigo`; los errores de campos incluyen `errores`.

| HTTP | Situación |
|---|---|
| 400 | JSON, tipos o restricciones de entrada inválidos |
| 401 | Identidad ausente o UUID inválido |
| 403 | Creación no autorizada, código `SIN_PERMISO` |
| 404 | Orden inexistente o ajena |
| 409 | Recursos insuficientes, confirmación de cola, cancelación, revisión o transición en conflicto |
| 422 | Datos incoherentes del tipo o acción no disponible |
| 503 | Dependencia HTTP no disponible |
| 202 | Cancelación externa solicitada todavía sin confirmación |

La saga persiste paso, intentos y último error; el programador selecciona reservas reintentables tras una espera de al menos diez segundos desde su actualización. Un fallo de consulta de mercado evita liberar la orden en ese ciclo. Un fallo en una orden se registra y no interrumpe todo el recorrido.

El consumo AMQP configura prefetch diez, dos reintentos con espera inicial de un segundo y multiplicador dos. Los mensajes inválidos se rechazan sin reencolado ordinario; la infraestructura debe dirigirlos a su DLQ. La publicación conserva eventos en PostgreSQL durante una caída del bus.

RabbitMQ se excluye del indicador de salud porque el outbox tolera su indisponibilidad. Esto exige monitorizar por separado cola, consumidor y publicación. El historial inmutable conserva la trazabilidad aun cuando una saga requiere reintentos o compensaciones.

## 7. Pruebas, operación y mantenimiento

### 7.1. Calidad y pruebas

Comandos PowerShell desde la raíz:

```powershell
.\mvnw.cmd -B test
.\mvnw.cmd -B compile checkstyle:check pmd:check
.\mvnw.cmd -B verify
```

[Makefile](Makefile) ofrece `make pruebas`, `make lint`, `make calidad` y `make integracion`. `verify` incluye compilación con advertencias como error, Checkstyle, PMD, pruebas y JaCoCo. El mínimo es 80 % de líneas cubiertas a nivel de conjunto, excluyendo la clase de arranque del umbral; el reporte se genera en `target/site/jacoco/index.html`.

Las pruebas cubren matriz y clases de estados, cadena de validación, tipos condicionales, capacidad, clientes, eventos, orden, firma, saga, vencimiento e interfaces web. Las integraciones de contexto usan PostgreSQL 17 Alpine con Testcontainers y requieren Docker; db01 y db02 apuntan al mismo contenedor mediante pools separados, por lo que prueban enrutamiento sin simular el retraso de una réplica real.

La colección [Postman](postman/ms04-revision.postman_collection.json) permite comprobar el flujo de revisión con dependencias y datos de prueba configurados:

```powershell
npx -y newman run postman/ms04-revision.postman_collection.json -e postman/local.postman_environment.json --env-var baseUrl=http://localhost:8104
```

La URL 8104 corresponde al valor predeterminado de integración; utilizar 8080 si se ejecutó localmente con el puerto estándar. Frente al gateway, suministrar identidad mediante el JWT válido del entorno, sin guardar credenciales en el repositorio.

El workflow [calidad.yml](.github/workflows/calidad.yml) ejecuta `make calidad` con Temurin 17 en PR hacia `main`. [cd.yml](.github/workflows/cd.yml) construye la imagen y recrea ms04 con el Compose externo al publicar en `main`; consulta salud hasta cuarenta veces con espera de tres segundos.

### 7.2. Monitoreo y logs

La exposición Actuator se limita a `health`. Supervisar salud de fuentes de datos, disponibilidad de db02 y replicación, profundidad de outbox e inbox, DLQ, antigüedad de sagas en reserva y órdenes en revisión o vencidas.

Los logs de aplicación identifican orden, evento, cambios de estado, reintentos y fallos de dependencias. La historia persistida aporta actor, secuencia, fecha y motivo. Evitar incorporar tokens, credenciales o cuerpos sensibles a registros operativos.

```powershell
curl.exe -f http://localhost:8080/actuator/health
docker logs --tail 100 ms04
```

Consultas operativas con acceso autorizado a db01:

```sql
SELECT count(*) AS pendientes, min(creado_en) AS mas_antiguo
FROM outbox WHERE publicado_en IS NULL;

SELECT paso, count(*) AS ordenes, min(actualizada_en) AS mas_antigua
FROM saga_orden GROUP BY paso;

SELECT estado, count(*) AS ordenes
FROM orden GROUP BY estado;
```

### 7.3. Diagnóstico

| Síntoma | Comprobación y acción |
|---|---|
| No arranca por db02 | Definir URL y credenciales; en local puede ser la misma base primaria |
| Error de migración o validación del esquema | Revisar permisos, historial Flyway y coherencia del esquema |
| Consulta no muestra una orden recién creada | Comprobar retraso de réplica; contrastar con respuesta de escritura en db01 |
| Creación devuelve 401/403 | Verificar gateway, UUID, rol y estado activo |
| Rechazo de fondos o acciones | Revisar previsualización, reservas existentes y disponibilidad en ms06 |
| Falta confirmación de encolado | Enviar `confirmarEncolado=true` tras aceptación expresa del usuario |
| Orden pendiente con saga de reserva | Revisar ms06, intentos y último error |
| Orden en cola no se libera | Verificar horario ms02, liberación programada y tareas activas |
| Orden EN_REVISION | Consultar motivo y reconfirmar o cancelar por su propietario |
| Cancelación devuelve 202 | Esperar confirmación de ms05; comprobar estado externo y evento de confirmación |
| Cancelación externa devuelve 401 | Revisar `MS05_INTERNAL_TOKEN` y configuración de ms05 |
| Orden vencida no procesada | Revisar estado elegible, cron, zona y ejecución del programador |
| Outbox crece con health UP | Revisar RabbitMQ, permisos, exchange, confirmaciones y publicador |
| Evento en DLQ | Inspeccionar contrato y causa; corregir y reentregar preservando identidad de evento |
| Intento de editar/borrar historial falla | Es la protección append-only; registrar la acción correctiva como nueva transición válida |

### 7.4. Mantenimiento

Respaldar conjuntamente órdenes, historial, ejecuciones, saga, cola, inbox y outbox para preservar coherencia. Conservar los identificadores de orden y evento durante restauración o reentrega. Planificar retención de eventos sin eliminar la información necesaria para deduplicar mensajes todavía reentregables.

Administrar la replicación db01/db02 y sus permisos fuera de la aplicación. Incorporar cambios de esquema mediante nuevas migraciones y mantener el historial inmutable. Antes de desplegar cambios en estados o contratos, ejecutar calidad y validar con los componentes de reserva y ejecución los flujos de compensación, reentrega y cancelación parcial.

**Verificación documental:** contenido basado en lectura de código, migraciones, pruebas, contratos y configuración. No se ejecutaron pruebas, instalaciones ni migraciones durante la elaboración del manual.
