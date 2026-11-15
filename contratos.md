# Contratos — ms04 Órdenes

> **Estado (5-nov):** implementados previsualizar, crear (con `Idempotency-Key`), historial, pendientes, detalle, estados y cancelar (antes del broker). Esquemas en `/docs/openapi.json` (por la IP: `/ms04/docs/`). Errores RFC 9457 con `codigo`: `FONDOS_INSUFICIENTES`, `ACCIONES_INSUFICIENTES`, `CONFIRMAR_ENCOLADO`, `ACCION_NO_DISPONIBLE`, `DATOS_INVALIDOS`, `SIN_PERMISO`, `NO_CANCELABLE` y `NO_EN_REVISION` (13-nov). Desde el 13-nov (AUD-171): En Revisión por `HorarioMercadoCambiado` y `POST /ordenes/{id}/reconfirmar`. Pendiente: `autorizar` y la cancelación en el broker (S5).

**Convenciones de rutas**

- Las rutas públicas se exponen como `/api/<ruta>` a través de inf01 (Nginx) y requieren el JWT emitido por ms01.
- `/interno/*` solo existe en la red `backend`; nunca se publica en inf01.

## Endpoints REST

| Método | Ruta | Acceso | Descripción |
|---|---|---|---|
| POST | `/ordenes/previsualizar` | JWT | Calcula total, comisión y validaciones sin crear la orden. |
| POST | `/ordenes` | JWT | Crea la orden y aparta en ms06 el saldo (compra) o las acciones (venta), también si queda en cola. Si el mercado está cerrado exige la confirmación de encolado; la orden en cola vence a medianoche tras 2 días hábiles (`expiraEn`). |
| GET | `/ordenes/capacidad?ticker=&tipo=MARKET\|LIMIT\|STOP_LOSS\|TAKE_PROFIT&precioLimite=` | JWT | Cuánto puede comprar o vender; admite MARKET, LIMIT, STOP_LOSS y TAKE_PROFIT. Las condiciones del precio de activación se validan al previsualizar. |
| GET | `/ordenes` | JWT | Historial con filtros (estado, ticker, fechas). |
| GET | `/ordenes/pendientes` | JWT | Órdenes pendientes y encoladas (con `liberarEn` y `expiraEn`). |
| GET | `/ordenes/{id}` | JWT | Detalle de la orden y su ejecución. |
| GET | `/ordenes/{id}/estados` | JWT | Historial de transiciones (quién, cuándo y por qué). Implementado en S4-04. |
| POST | `/ordenes/{id}/autorizar` | JWT | Segunda autorización de una orden grande. |
| POST | `/ordenes/{id}/reconfirmar` | JWT | Devuelve a la cola una orden EN_REVISION con el horario nuevo (AUD-171). |
| POST | `/ordenes/{id}/cancelar` | JWT | Cancela la orden si el mercado todavía no la procesó (también EN_REVISION, devolviendo lo apartado). |

## Llamadas síncronas a otros servicios

| Destino | Interfaz | Motivo |
|---|---|---|
| ms06 | `POST /interno/fondos/validar` | Validar fondos (compra) o acciones (venta). |
| ms06 | `POST /interno/comisiones/calcular` | Comisión para la previsualización y la orden. |
| ms06 | `POST /interno/reservas`, `DELETE /interno/reservas/{id}` | Crear o liberar la reserva de la saga. |
| ms12 → ms04 | `POST /interno/ordenes/previsualizar` `{ usuarioId, orden }` · `GET /interno/ordenes?ids=` | **15-nov (AUD-214):** previsualiza con el saldo del cliente y consulta las órdenes firmadas (`{ usuarioId, comisionistaId, orden }`). |
| ms02 | `GET /acciones/{ticker}`, `GET /mercados/{codigo}/estado` | Acción habilitada, mercado y horario. |
| ms03 | `GET /cotizaciones/{ticker}` | Precio de referencia de las órdenes a mercado. |
| ms05 | `GET /interno/ordenes/{id}/estado-externo` | Confirmar el estado en el broker antes de cancelar. |
| ms05 | `POST /interno/ordenes/{id}/cancelar` | Solicitar la cancelación en el broker. |

## Eventos publicados (RabbitMQ, con outbox)

| Evento | Canal | Consumidores |
|---|---|---|
| `OrdenCreada` | `/critico` → `/soporte` | ms09, ms12 |
| `OrdenLista` | `/critico` | ms05 |
| `OrdenEstadoCambiado` | `/critico` → `/soporte` | ms08, ms09, ms10, ms13 |
| `OrdenCancelada` | `/critico` → `/soporte` | ms06, ms08, ms09. `motivo`: `USUARIO` o `VENCIMIENTO` (orden en cola que expiró; su estado queda `EXPIRADA`). ms06 libera la reserva igual en ambos casos. |

### Payload de `OrdenEstadoCambiado` (S4-04, pendiente de contrato definitivo)

El sobre común es `eventId`, `tipo`, `version`, `productor`, `ocurridoEn`. Los datos
implementados son:

| Campo | Tipo | Origen |
|---|---|---|
| `ordenId` | UUID | Orden afectada. |
| `usuarioId` | UUID | Dueño de la orden; ms13 lo necesita para enrutar por usuario. |
| `estadoAnterior` | string | Estado antes de la transición. |
| `estadoNuevo` | string | Estado después de la transición. |
| `actor` | string | `USUARIO`, `SISTEMA`, `MS01`, `MS02`, `MS05`, `MS06` o `MS12`. |
| `actorId` | string, nulo | Identificador del actor cuando aplica. |
| `motivo` | string | Motivo auditado de la transición. |

Pendiente: confirmar el esquema exacto con el documento de contratos de eventos y con
ms08, ms09, ms10 y ms13 antes de declararlo definitivo. No se publica al crear la
orden; solo en transiciones posteriores.

## Eventos consumidos (con inbox por `event_id`)

| Evento | Publicador | Efecto en ms04 |
|---|---|---|
| `OrdenEjecutada` / `OrdenEjecucionParcial` | ms05 | Actualiza el estado de la orden. |
| `OrdenRechazada` | ms05 | Marca la orden como rechazada (ms06 compensa). |
| `MercadoAbierto` | ms02 | Libera las órdenes encoladas e inicia su saga. |
| `HorarioMercadoCambiado` | ms02 | Pasa a En Revisión las órdenes PENDIENTE que siguen en cola en ese mercado (`mercadoCodigo`); las demás no cambian. Publica `OrdenEstadoCambiado` por cada una (ms08 avisa, ms13 actualiza la pantalla). |
| `OrdenFirmada` | ms12 | Registra la firma del comisionista y continúa el flujo. |
| `UsuarioEstadoCambiado` | ms01 | Bloquea nuevas órdenes de usuarios restringidos. |

### Tipos condicionales

`STOP_LOSS` utiliza `precioStop` y solo admite ventas. `TAKE_PROFIT` utiliza `precioLimite` y solo admite ventas. Alpaca no tiene un tipo independiente `take_profit`; ms05 deberá representarlo como una orden límite o mediante una estructura bracket/OCO/OTO según el flujo de ejecución.