# AUD-214 · OrdenFirmada → FIRMADA_COMISIONISTA (15-nov)

ms12 decide quién firma por quién (escenario 6) y publica `OrdenFirmada` en `/critico`; inf05 ya
enlaza ese evento a `ms04.eventos`. ms04 no conoce reglas de asesoría:

1. El consumidor desvía `OrdenFirmada` a `FirmasServicio` (fuera de la transacción del inbox,
   porque previsualiza y reserva por HTTP). La idempotencia es el `ordenId` que trae el evento.
2. Previsualiza con el saldo del cliente. Si alcanza: crea la orden con ese id a nombre del
   cliente (`Orden.firmada`, actor MS12, `comisionista_id`), la pasa a FIRMADA_COMISIONISTA y
   sigue la saga normal (`avanzar` acepta PENDIENTE o FIRMADA_COMISIONISTA): reserva en ms06,
   ENVIADA y `OrdenLista` con el `comisionistaId`, o cola si el mercado está cerrado.
3. Si no alcanza o la acción no se puede operar: la orden queda RECHAZADA con el motivo, para
   que el cliente y ms12 la vean. Sin `mercadoCodigo` en el evento va a la DLQ.

La matriz suma FIRMADA_COMISIONISTA → RECHAZADA, EXPIRADA, EN_REVISION y DETENIDA (lo mismo que
una PENDIENTE en la saga). Para ms12: `POST /interno/ordenes/previsualizar` y
`GET /interno/ordenes?ids=`.

Verificación: `./mvnw verify` (Checkstyle, PMD, 90 pruebas con PostgreSQL de Testcontainers),
incluida `OrdenesFirmadasIntegracionTest`.
