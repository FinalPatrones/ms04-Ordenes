# 2026-11-05 · Previsualización y saga de compra y venta (S4-05, S4-06, S4-09)

Sobre la máquina de estados de Laura (`feature/ms04-maquina-estados-ordenes`, S4-04).

## Flujo
1. `POST /ordenes/previsualizar`: acción y horario de ms02, precio de ms03 (MARKET) o el límite
   (LIMIT), comisión y saldo de ms06. No guarda nada.
2. `POST /ordenes` (con `Idempotency-Key`): PENDIENTE + `OrdenCreada` + `OrdenEstadoCambiado`.
   - Mercado abierto: reserva síncrona en ms06 → ENVIADA + `OrdenLista` (misma transacción).
   - Mercado cerrado: exige `confirmarEncolado=true`; queda PENDIENTE con fila en `orden_encolada`
     (no es un estado, Tabla 5). El programador la libera al abrir (consulta ms02 o `MercadoAbierto`).
   - ms06 rechaza (409) → RECHAZADA. ms06 no responde → reintentos cada 10 s; al 5.º, RECHAZADA.
3. Eventos de ms05 con inbox: parcial → EN_EJECUCION y `ejecucion_orden`; total → EJECUTADA;
   `OrdenRechazada` → RECHAZADA (broker), FALLIDA (envío) o CANCELADA si ya había una parte.
4. `POST /ordenes/{id}/cancelar` solo antes del broker (PENDIENTE); en el broker llega en S5.

## Decisiones
- Acciones enteras y vigencia del día (Alpaca no permite fracciones en LIMIT GTC).
- `OrdenEstadoCambiado` suma `ticker`, `lado`, `actorTipo` y `secuencia` (= número de la transición).
- Errores RFC 9457 con `codigo`; se conserva `mensaje` para el cliente existente del historial.
- Calidad agregada: springdoc, Checkstyle, PMD (se excluye `AvoidFieldNameMatchingMethodName`,
  estilo de los records), JaCoCo, `Makefile`, `calidad.yml`. Se corrigieron tabuladores, avisos de
  PMD y la complejidad de `Orden.validarCondicionesEspeciales` sin cambiar su comportamiento.

## Verificación
`make calidad`: 40 pruebas (15 de la saga sobre PostgreSQL real con Flyway V1–V3), cobertura 88 %.

## Corrección en producción (5-nov): 500 al previsualizar
En la VPS `POST /ordenes/previsualizar` respondía 500: `StreamReadException: Unexpected character
('<')`. Uno de los servicios consultados (ms02, ms03 o ms06) devolvió HTML con estado 2xx y ms04 no
lo manejaba. Ahora los clientes piden `Accept: application/json` y, si la respuesta no es JSON,
ms04 responde 503 con el servicio culpable y deja en el log el inicio del cuerpo (sin datos del
usuario) para identificar el origen.
