# Backlog — ms04 Órdenes

## 2026-11-05 · Sprint 4 (rama `feat/ms04/ordenes/saga-compra-venta`)
- [x] S4-05 previsualización · S4-06 saga de compra · S4-09 venta validando la posición.
- [x] Encolado fuera de horario con liberación programada o por `MercadoAbierto`.
- [ ] Autorización de órdenes grandes, cancelación en el broker, `UsuarioEstadoCambiado` (S5).

## 2026-11-08 · Saldo apartado al encolar y vencimiento (rama `feat/ms04/ordenes/reserva-al-encolar-vencimiento`)
- [x] La reserva en ms06 se hace al confirmar, también en cola: no se puede encolar más de lo que se tiene.
- [x] Órdenes en cola vencen tras 2 días hábiles del mercado (calendario de ms02), a medianoche; la limpieza las pasa a `EXPIRADA` y devuelve lo apartado.
- [x] Margen de las compras a mercado: 2 % (antes 5 %).
- [x] `GET /ordenes/capacidad`: cuánto puede comprar y vender.
- [ ] Regenerar `docs/endpoints/openapi.yaml` desde `/docs/openapi.json` (no incluye `/ordenes/capacidad` ni `expiraEn`).
- [ ] Colección Postman de ms04 (no existe `postman/`): previsualizar, crear, capacidad, cancelar.
- [ ] Orden a mercado en cola con salto de precio > 2 % al abrir: hoy ms06 registra un sobregiro. Evaluar recalcular al liberar y rechazar o ajustar la reserva.
- [ ] Evento propio `OrdenExpirada` si ms08 debe notificar distinto del "cancelada" (hoy va como `OrdenCancelada` con motivo `VENCIMIENTO`).


## S5

- [x] S5-05 · Cancelación de órdenes y remanentes validando el estado real del broker.
- [x] S5-05 · Órdenes nativas Stop Loss y Take Profit implementadas y probadas con pruebas unitarias.
- [ ] S5-05 · Prueba en el sandbox de Alpaca: confirmar órdenes de venta stop y limit con `time_in_force=gtc`, que `stopped` no libere la reserva antes de tiempo y que la ejecución actualice la orden. ms04 y ms05 deben desplegarse juntos.
- [ ] S5-07 · Consumir `MercadoAbierto` para liberar órdenes en cola.