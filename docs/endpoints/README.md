# ms04 — Órdenes · Endpoints

Documentación de la API pública del microservicio **ms04 Órdenes** (dominio Trading).
Contrato completo y esquemas: [`openapi.yaml`](openapi.yaml).

## 1. Descripción

ms04 es el **núcleo del negocio** de Acciones UD. Recibe, valida y gobierna el ciclo
de vida de las órdenes de compra y venta (**Market, Limit, Stop Loss y Take Profit**),
aplica la cadena de validaciones (mercado abierto, usuario habilitado, límite diario,
fondos o acciones suficientes y doble autorización) y **orquesta la saga** con
**ms06** (reserva y liberación de fondos) y **ms05** (ejecución en el broker).

Mantiene la máquina de estados de cada orden con historial de transiciones (actor,
fecha y motivo), soporta encolado fuera de horario, cancelación validada con el broker
y segunda autorización para órdenes grandes. Todas las rutas se publican a través del
Gateway bajo `/api` y exigen JWT emitido por ms01.

## 2. Resumen de endpoints

| Método | Ruta pública | Propósito |
|---|---|---|
| POST | `/api/ordenes/previsualizar` | Calcula total, comisión y validaciones sin crear la orden. |
| POST | `/api/ordenes` | Crea la orden y orquesta la saga con ms05 y ms06. |
| GET | `/api/ordenes` | Historial de órdenes con filtros y paginación. |
| GET | `/api/ordenes/pendientes` | Órdenes pendientes y encoladas. |
| GET | `/api/ordenes/{id}` | Detalle de la orden y su ejecución. |
| GET | `/api/ordenes/{id}/estados` | Historial de transiciones de estado. |
| POST | `/api/ordenes/{id}/autorizar` | Segunda autorización de una orden grande. |
| POST | `/api/ordenes/{id}/cancelar` | Cancela una orden aún no procesada por el broker. |

## 3. Detalle técnico

**Convenciones comunes**

- Autenticación obligatoria: `Authorization: Bearer <JWT>`.
- En esta primera iteración, la identidad se recibe en `X-Usuario-Id: <UUID>`;
  la integración con JWT queda pendiente de la infraestructura transversal.
- Cuerpo de petición y respuesta: `application/json`.
- Errores: `application/problem+json` (RFC 7807) con `type`, `title`, `status`,
  `detail`, `instance`, `code`, `traceId` y `errors[]`.
- Identificadores: UUID. Fechas: ISO 8601 UTC.
- Creación idempotente: cabecera obligatoria `Idempotency-Key: <UUID>` en `POST /api/ordenes`.

### Previsualizar orden

- `POST /api/ordenes/previsualizar`
- Cuerpo: `ticker`, `tipoOrden`, `lado`, `cantidad`, `precioLimite`, `precioStop`, `vigencia`.
- Respuesta `200`: `valida`, precios, `subtotal`, `comision`, `total`, `moneda`,
  `mercadoAbierto`, `encolable`, `requiereDobleAutorizacion` y `validaciones[]`.
- Errores: `400`, `401`, `403`, `422`, `503`.

```json
{
  "valida": true,
  "ticker": "AAPL",
  "tipoOrden": "LIMITE",
  "lado": "COMPRA",
  "cantidad": 10,
  "precioReferencia": 185.42,
  "precioLimite": 185.50,
  "subtotal": 1855.00,
  "comision": 2.78,
  "total": 1857.78,
  "moneda": "USD",
  "mercadoAbierto": true,
  "encolable": false,
  "requiereDobleAutorizacion": false,
  "validaciones": [
    { "regla": "MERCADO_ABIERTO", "resultado": "APROBADA", "mensaje": "El mercado se encuentra abierto." },
    { "regla": "FONDOS_SUFICIENTES", "resultado": "APROBADA", "mensaje": "Saldo disponible suficiente." }
  ]
}
```

### Crear orden

- `POST /api/ordenes`
- Cabeceras: `Authorization`, `Idempotency-Key`.
- Cuerpo: `ticker`, `tipoOrden`, `lado`, `cantidad`, `precioLimite`, `precioStop`,
  `vigencia` (`DIA` | `GTC`) y `confirmarEncolado`.
- La creación persiste la orden en `PENDIENTE`, agrega la transición inicial al
  historial y registra `OrdenCreada` en el outbox transaccional. No consulta ms05
  ni ms06 en esta iteración.
- Respuesta `201`: orden creada; cabecera `Location` con la URI del recurso.
- Errores: `400`, `401`, `403`, `409`, `422`, `503`.

```json
{
  "id": "3f1c2a9e-7b4d-4c1a-9e2f-8a6b5d4c3e21",
  "usuarioId": "8d2f4a10-1c3b-4e5f-9a7b-6c8d9e0f1a2b",
  "ticker": "AAPL",
  "tipoOrden": "LIMITE",
  "lado": "COMPRA",
  "cantidad": 10,
  "precioReferencia": 185.42,
  "precioLimite": 185.50,
  "precioStop": null,
  "subtotal": 1855.00,
  "comision": 2.78,
  "total": 1857.78,
  "moneda": "USD",
  "vigencia": "DIA",
  "estado": "PENDIENTE",
  "requiereDobleAutorizacion": false,
  "mercadoAbierto": true,
  "encolada": false,
  "creadaEn": "2026-10-30T14:32:10Z",
  "actualizadaEn": "2026-10-30T14:32:10Z",
  "version": 1
}
```

### Historial y pendientes

- `GET /api/ordenes`: filtros de consulta `estado`, `ticker`, `tipoOrden`, `lado`,
  `desde`, `hasta`, `page`, `size`. Respuesta `200`: `content[]`, `page`, `size`,
  `totalElements`, `totalPages`. Errores: `400`, `401`, `403`.
- `GET /api/ordenes/pendientes`: parámetros `page` y `size`. Respuesta `200`: misma
  estructura paginada. Errores: `401`, `403`.

### Detalle de la orden

- `GET /api/ordenes/{id}`
- Ruta: `id` (UUID de la orden).
- Respuesta `200`: orden completa, incluido `ejecucion` (`brokerOrderId`,
  `cantidadEjecutada`, `precioEjecucion`, `ejecutadaEn`) cuando exista.
- Errores: `401`, `403`, `404`.

### Historial de estados

- `GET /api/ordenes/{id}/estados`
- Ruta: `id` (UUID de la orden).
- Respuesta `200`: `ordenId` y `estados[]` con `numero` secuencial por orden,
  `estadoAnterior` (nulo en la transición inicial), `estadoNuevo`, `actor`,
  `actorId`, `motivo`, `ocurridaEn`.
- Errores: `401`, `403`, `404`.
- Implementado en S4-04; cada transición posterior guarda además el evento
  `OrdenEstadoCambiado` en el outbox.

### Segunda autorización

- `POST /api/ordenes/{id}/autorizar`
- Ruta: `id` (UUID de la orden).
- Cuerpo: `decision` (`APROBAR` | `RECHAZAR`) y `observacion` opcional.
- Condición: orden `PENDIENTE` con `requiereDobleAutorizacion: true`; el autorizador
  no puede ser el creador.
- Respuesta `200`: orden actualizada.
- Errores: `400`, `401`, `403`, `404`, `409`, `422`.

### Cancelar orden

- `POST /api/ordenes/{id}/cancelar`
- Ruta: `id` (UUID de la orden).
- Cuerpo: `motivo` (obligatorio, máximo 500 caracteres).
- Comportamiento: valida con ms05 el estado externo antes de cancelar en el broker.
- Para `ENVIADA → CANCELADA`, esa verificación debe confirmar que el broker aún
  no aceptó la orden. Para `EN_EJECUCION → CANCELADA`, debe confirmar que se
  conserva el remanente; las ejecuciones parciales no crean una transición.
- Respuesta `200`: orden con `estado: "CANCELADA"`.
- Errores: `400`, `401`, `403`, `404`, `409`, `422`, `503`.

## Estados de la orden

`PENDIENTE`, `FIRMADA_COMISIONISTA`, `ENVIADA`, `EN_EJECUCION`, `EJECUTADA`,
`CANCELADA`, `RECHAZADA`, `EXPIRADA`, `EN_REVISION`, `FALLIDA`, `DETENIDA`.

## Errores comunes

| Código | Situación |
|---|---|
| `400` | Cuerpo o parámetros inválidos. |
| `401` | JWT ausente, inválido o expirado. |
| `403` | Usuario sin permiso sobre la orden o la operación. |
| `404` | Orden no encontrada. |
| `409` | Conflicto de estado o de clave de idempotencia. |
| `422` | Regla de negocio incumplida (fondos, límite, doble autorización, etc.). |
| `503` | ms05 o ms06 no disponible. |
