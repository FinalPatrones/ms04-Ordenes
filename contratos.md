# Contratos — ms04 Órdenes

> **Estado: borrador.** Solo se enuncian los endpoints y eventos que debe tener el servicio. Los esquemas de petición y respuesta, los códigos de error y el versionado se definirán durante el desarrollo.

**Convenciones de rutas**

- Las rutas públicas se exponen como `/api/<ruta>` a través de inf01 (Nginx) y requieren el JWT emitido por ms01.
- `/interno/*` solo existe en la red `backend`; nunca se publica en inf01.

## Endpoints REST

| Método | Ruta | Acceso | Descripción |
|---|---|---|---|
| POST | `/ordenes/previsualizar` | JWT | Calcula total, comisión y validaciones sin crear la orden. |
| POST | `/ordenes` | JWT | Crea la orden; si el mercado está cerrado exige la confirmación de encolado. |
| GET | `/ordenes` | JWT | Historial con filtros (estado, ticker, fechas). |
| GET | `/ordenes/pendientes` | JWT | Órdenes pendientes y encoladas. |
| GET | `/ordenes/{id}` | JWT | Detalle de la orden y su ejecución. |
| GET | `/ordenes/{id}/estados` | JWT | Historial de transiciones (quién, cuándo y por qué). |
| POST | `/ordenes/{id}/autorizar` | JWT | Segunda autorización de una orden grande. |
| POST | `/ordenes/{id}/cancelar` | JWT | Cancela la orden si el mercado todavía no la procesó. |

## Llamadas síncronas a otros servicios

| Destino | Interfaz | Motivo |
|---|---|---|
| ms06 | `POST /interno/fondos/validar` | Validar fondos (compra) o acciones (venta). |
| ms06 | `POST /interno/comisiones/calcular` | Comisión para la previsualización y la orden. |
| ms06 | `POST, DELETE /interno/reservas` | Crear o liberar la reserva de la saga. |
| ms05 | `GET /interno/ordenes/{id}/estado-externo` | Confirmar el estado en el broker antes de cancelar. |
| ms05 | `POST /interno/ordenes/{id}/cancelar` | Solicitar la cancelación en el broker. |

## Eventos publicados (RabbitMQ, con outbox)

| Evento | Canal | Consumidores |
|---|---|---|
| `OrdenCreada` | `/critico` → `/soporte` | ms09, ms12 |
| `OrdenLista` | `/critico` | ms05 |
| `OrdenEstadoCambiado` | `/critico` → `/soporte` | ms08, ms09, ms10, ms13 |
| `OrdenCancelada` | `/critico` → `/soporte` | ms06, ms08, ms09 |

## Eventos consumidos (con inbox por `event_id`)

| Evento | Publicador | Efecto en ms04 |
|---|---|---|
| `OrdenEjecutada` / `OrdenEjecucionParcial` | ms05 | Actualiza el estado de la orden. |
| `OrdenRechazada` | ms05 | Marca la orden como rechazada (ms06 compensa). |
| `MercadoAbierto` | ms02 | Libera las órdenes encoladas e inicia su saga. |
| `HorarioMercadoCambiado` | ms02 | Pasa las órdenes afectadas a En Revisión. |
| `OrdenFirmada` | ms12 | Registra la firma del comisionista y continúa el flujo. |
| `UsuarioEstadoCambiado` | ms01 | Bloquea nuevas órdenes de usuarios restringidos. |
