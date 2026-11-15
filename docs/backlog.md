# Backlog — ms04 Órdenes

## 2026-11-05 · Sprint 4 (rama `feat/ms04/ordenes/saga-compra-venta`)
- [x] 15-nov · **AUD-214:** consumo de `OrdenFirmada` (ms12): la orden se crea a nombre del cliente con el id del evento, pasa a FIRMADA_COMISIONISTA (actor MS12) y entra a la saga; sin fondos queda RECHAZADA con el motivo. `POST /interno/ordenes/previsualizar` y `GET /interno/ordenes?ids=` para ms12. FIRMADA_COMISIONISTA admite RECHAZADA, EXPIRADA, EN_REVISION y DETENIDA. Rama `feat/ms04/ordenes/orden-firmada`. Apunte `2026-11-15-orden-firmada.md`.
- [x] S4-05 previsualización · S4-06 saga de compra · S4-09 venta validando la posición.
- [x] Encolado fuera de horario con liberación programada o por `MercadoAbierto`.
- [ ] Autorización de órdenes grandes, cancelación en el broker, `UsuarioEstadoCambiado` (S5).

## 2026-11-08 · Saldo apartado al encolar y vencimiento (rama `feat/ms04/ordenes/reserva-al-encolar-vencimiento`)
- [x] La reserva en ms06 se hace al confirmar, también en cola: no se puede encolar más de lo que se tiene.
- [x] Órdenes en cola vencen tras 2 días hábiles del mercado (calendario de ms02), a medianoche; la limpieza las pasa a `EXPIRADA` y devuelve lo apartado.
- [x] Margen de las compras a mercado: 2 % (antes 5 %).
- [x] `GET /ordenes/capacidad`: cuánto puede comprar y vender.
- [ ] Regenerar `docs/endpoints/openapi.yaml` desde `/docs/openapi.json` (no incluye `/ordenes/capacidad` ni `expiraEn`).
- [~] Colección Postman de ms04: el 13-nov se creó `postman/ms04-revision.postman_collection.json` (En Revisión). Faltan previsualizar, crear, capacidad y cancelar.
- [ ] Orden a mercado en cola con salto de precio > 2 % al abrir: hoy ms06 registra un sobregiro. Evaluar recalcular al liberar y rechazar o ajustar la reserva.
- [ ] Evento propio `OrdenExpirada` si ms08 debe notificar distinto del "cancelada" (hoy va como `OrdenCancelada` con motivo `VENCIMIENTO`).


## S5

- [x] S5-05 · Cancelación de órdenes y remanentes validando el estado real del broker.
- [x] S5-05 · Órdenes nativas Stop Loss y Take Profit implementadas y probadas con pruebas unitarias.
- [ ] S5-05 · Prueba en el sandbox de Alpaca: confirmar órdenes de venta stop y limit con `time_in_force=gtc`, que `stopped` no libere la reserva antes de tiempo y que la ejecución actualice la orden. ms04 y ms05 deben desplegarse juntos.
- [ ] S5-07 · Consumir `MercadoAbierto` para liberar órdenes en cola.

## 2026-11-13 · En Revisión por cambio de horario (rama `feat/ms04/ordenes/en-revision-por-horario`, AUD-171)
- [x] `HorarioMercadoCambiado` (ms02) pasa a `EN_REVISION` las órdenes en cola de ese mercado; otros mercados y las ya liberadas no cambian. Inbox: un evento repetido no las toca dos veces.
- [x] `POST /ordenes/{id}/reconfirmar`: vuelve a la cola con la próxima apertura de ms02 (o se envía si está abierto), con la misma reserva.
- [x] `POST /ordenes/{id}/cancelar` acepta `EN_REVISION` y devuelve lo apartado; una orden en revisión sin resolver también vence a los 2 días hábiles.
- [ ] Limitar la revisión a las órdenes cuya liberación cae en o después de `fecha` del evento (hoy, por seguridad, todas las en cola del mercado).

