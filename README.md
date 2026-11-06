# ms04 — Órdenes

Microservicio de **Acciones UD**, plataforma web de day trading del proyecto final de *Diseño Arquitectural de Software y Patrones* (Universidad Distrital).

| Campo | Valor |
|---|---|
| ID | ms04 |
| Dominio | Trading |
| Lenguaje / framework | Java · Spring Boot |
| Almacenamiento | db01 PostgreSQL (`bd_ordenes`) · db02 réplica (lecturas del historial) |
| Contratos | [contratos.md](contratos.md) (borrador) |
| Estado | S4-04: máquina de estados, historial y outbox implementados; resto del alcance pendiente |

## Qué hace

Es el **núcleo del negocio**: recibe, valida y gobierna el ciclo de vida de cada orden, **orquesta la saga** de compra y venta y deja la trazabilidad de cada transición.

- Órdenes de compra y venta: Market, Limit, Stop Loss y Take Profit.
- Previsualización: total, comisión y resultado de las validaciones antes de confirmar.
- Cadena de validación: mercado abierto, usuario no restringido, límite diario, fondos o acciones suficientes (ms06) y doble autorización para órdenes grandes.
- Máquina de estados de la orden con historial de transiciones (actor, hora y motivo).
- Saga: reservar saldo, enviar a ejecución y confirmar o compensar.
- Encolado fuera de horario con confirmación del usuario y liberación al recibir `MercadoAbierto`.
- Cancelación de órdenes pendientes, validando con ms05 que el broker no las haya procesado.
- Paso automático a **En Revisión** ante `HorarioMercadoCambiado`; expiración según vigencia.
- Recepción de órdenes firmadas por comisionista (`OrdenFirmada` de ms12).

## Para qué lo hace

Una orden mal validada o en un estado imposible significa dinero perdido o una operación que no se puede justificar ante cumplimiento. ms04 concentra todas las reglas de la orden en un único agregado para que **ningún otro servicio pueda dejarla en un estado inválido**, coordina a ms06 (dinero) y ms05 (broker) sin que ellos se conozcan entre sí, y registra cada cambio para el no repudio y la auditoría.

## Cómo lo hace

**Stack previsto**

- Spring Boot con Spring Data JPA (transacciones ACID) y una matriz explícita `TransicionesOrden` como única fuente de verdad de los estados y transiciones.
- `BigDecimal` en un objeto de valor `Dinero`.
- Spring AMQP para RabbitMQ (inf02, vhost `/critico`).
- **Arquitectura hexagonal:** el dominio se prueba sin RabbitMQ, sin base de datos y sin Alpaca.

**Validación como cadena de filtros:** cada regla (mercado abierto, usuario no restringido, límite diario, fondos, doble autorización) es un filtro. Agregar una regla es agregar un filtro, sin modificar los existentes, y la cadena **falla rápido** antes de reservar saldo o llamar al broker.

**Saga orquestada**

| Paso | Acción | Mecanismo |
|---|---|---|
| 1 | Valida y reserva saldo o acciones en ms06 | Llamada síncrona `POST /interno/reservas` |
| 2 | Publica la orden lista para ejecución | Evento `OrdenLista` (`/critico`) |
| 3 | ms05 la envía al broker | ext01 Alpaca Broker API |
| 4a | Ejecutada: ms06 liquida y ms04 actualiza el estado | Evento `OrdenEjecutada` |
| 4b | Rechazada: ms06 libera la reserva (compensación) y ms04 actualiza el estado | Evento `OrdenRechazada` |

**Fuera de horario:** la orden se guarda en db01 como encolada y la saga arranca al recibir `MercadoAbierto`. **No espera dentro de RabbitMQ.**

**Consistencia:** outbox transaccional para todos sus eventos (el evento sale si y solo si la orden se guardó) e **inbox** por `event_id` para no aplicar dos veces un evento duplicado.

**Historial:** las transiciones tienen un número secuencial por orden. La migración `V2__historial_estados_append_only.sql`, el mapeo JPA y un trigger de PostgreSQL impiden modificar o borrar el historial.

**Cancelación condicionada:** `ENVIADA → CANCELADA` exige que el estado del broker haya sido verificado y que la orden aún no haya sido aceptada. `EN_EJECUCION → CANCELADA` exige confirmar que se conserva el remanente; las ejecuciones parciales no constituyen una transición adicional.

**Lecturas:** lo recién escrito y las validaciones van al primario (db01); el historial pesado va a la réplica (db02).

**Datos**

| Almacén | Contenido |
|---|---|
| db01 · `bd_ordenes` | órdenes, transiciones, encoladas, outbox, inbox |
| db02 | lecturas del historial |

**Eventos**

- Publica: `OrdenCreada`, `OrdenLista`, `OrdenEstadoCambiado`, `OrdenCancelada`.
- Consume: `OrdenEjecutada` y `OrdenRechazada` (ms05), `MercadoAbierto` y `HorarioMercadoCambiado` (ms02), `OrdenFirmada` (ms12), `UsuarioEstadoCambiado` (ms01).

**Principios de diseño**

| Principio | Qué facilita |
|---|---|
| Agregado con invariantes (DDD) | Las reglas y transiciones válidas viven en un solo objeto. |
| Arquitectura hexagonal | El dominio se prueba aislado de la infraestructura. |
| Fallar rápido | Se rechaza antes de reservar saldo o enviar al broker. |
| Abierto/cerrado (filtros) | Una regla nueva es un filtro nuevo. |
| Consistencia local + outbox | No hay órdenes sin evento ni eventos sin orden. |
| Saga con compensación | Si la ejecución falla, la reserva se libera de forma trazable. |
| Trazabilidad por diseño | Cada transición guarda actor, hora y motivo. |

## Pendientes

- **Contrato de `OrdenEstadoCambiado`:** el payload implementado en S4-04 usa el sobre común y los campos `ordenId`, `usuarioId`, `estadoAnterior`, `estadoNuevo`, `actor`, `actorId` y `motivo`; falta un contrato detallado y la confirmación formal de los consumidores.
- **Creación de órdenes:** `POST /ordenes` persiste los datos propios de la orden, registra su transición inicial `PENDIENTE` y genera `OrdenCreada` en el outbox. La identidad temporal se recibe mediante `X-Usuario-Id` hasta integrar JWT.
- **Precio de referencia:** al crear una orden, ms04 consulta `GET /cotizaciones/{ticker}` en ms03 por REST. El valor `ultimoPrecio` y `precioEn` se guardan en la orden; no se usan RabbitMQ ni Redis para esta consulta. Las cotizaciones no disponibles o desactualizadas impiden crear la orden.
- **PV-03:** tipos de orden que Alpaca soporta de forma nativa (limit, stop, take profit, trailing stop).
- Tensión con los requerimientos: CU-12 (disparo interno de órdenes condicionales) frente a DT-04 (órdenes nativas en el broker).

## Ejecución local

Spring Boot 4.1.1, Maven, Java 17. S4-04 agrega Spring Data JPA, Flyway, PostgreSQL y Spring AMQP sobre el esqueleto inicial.

```bash
./mvnw test              # pruebas
./mvnw spring-boot:run   # levanta el servicio en http://localhost:8080
```

Requiere JDK 17 o superior.

## Referencias

- Catálogo de arquitectura, secciones 4.1, 9.2 y 10.1 (DT-01 a DT-05).
- [contratos.md](contratos.md)
