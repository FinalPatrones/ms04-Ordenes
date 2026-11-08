# 2026-11-08 · Saldo apartado al encolar, vencimiento de la cola y margen del 2 %

Rama `feat/ms04/ordenes/reserva-al-encolar-vencimiento` (desde `origin/main`).

## Hallazgo

Con el mercado cerrado, ms04 validaba el saldo al confirmar pero **reservaba en ms06 solo al liberar** la orden. Como nada quedaba apartado, cada orden nueva se comparaba con el mismo saldo: con USD 100 se podían encolar diez órdenes de USD 90, y al abrir el mercado nueve quedaban `RECHAZADA`. Además ninguna orden en cola vencía (el estado `EXPIRADA` existía pero nada lo asignaba) y el margen de las compras a mercado era 5 %.

## Decisiones (reglas de negocio dadas por el equipo el 8-nov)

1. **Saldo apartado al encolar.** `OrdenServicio.avanzar` reserva siempre que la orden no tenga reserva, esté o no en cola; solo envía (`ENVIADA` + `OrdenLista`) si ya no está en cola. Al liberarse usa la reserva que tiene (no reserva dos veces). Si ms06 rechaza al encolar: `RECHAZADA` y fuera de la cola. Si ms06 no responde: se reintenta igual que con el mercado abierto (`reservasPorReintentar` ahora busca `PENDIENTE` sin `reserva_id`, en cola o no).
2. **Vencimiento: 2 días hábiles, a medianoche.** Al encolar se fija `orden.expira_en` (columna de V3 que no se usaba) = medianoche, en la zona del mercado, que cierra el 2.º día hábil siguiente a la confirmación. Hábil = lunes a viernes sin feriados del calendario de ms02 (`GET /mercados/{codigo}/calendario`). Ej.: confirmada el sábado → vence el miércoles 00:00. Si ms02 no responde, se cuentan solo fines de semana (no se bloquea la orden).
   - `VencimientoProgramado` corre con `cron 0 0 0 * * *` en `America/New_York` y pasa a `EXPIRADA` toda orden `PENDIENTE` con `expira_en <= ahora`: sale de la cola, publica `OrdenCancelada` con `motivo: VENCIMIENTO` (ms06 ya compensa con ese evento) y llama a `DELETE /interno/reservas/{id}`. Si ms04 estaba caído a medianoche, la siguiente noche las recoge.
   - Las órdenes que ya están en el bróker no cambian: van con `time_in_force: day` y Alpaca las vence al cierre.
3. **Margen del 2 %** (`ms04.margen-mercado=0.02`): cubre el cambio de precio entre la previsualización y la ejecución de una compra a mercado; lo que sobra se devuelve al liquidar (ms06).
4. **Cuánto puede comprar y vender:** `GET /ordenes/capacidad?ticker=&tipo=&precioLimite=`. Compra: acciones enteras `n` tales que `(valor + comisión) × (1 + margen) ≤ saldo disponible`, con la misma cuenta y redondeo que la reserva de la saga (se ajusta hacia abajo si el redondeo se pasa un centavo). Venta: acciones libres (ms06 ya descuenta las apartadas). El saldo disponible de ms06 ya descuenta lo apartado en otras órdenes, también las de la cola.

Configuración nueva (todas con valor por defecto; nada en Infisical): `MS04_VENCIMIENTO_DIAS_HABILES` (2), `MS04_VENCIMIENTO_ZONA` (`America/New_York`), `MS04_VENCIMIENTO_CRON` (`0 0 0 * * *`). `MS04_MARGEN_MERCADO` pasa a 0.02 por defecto (no está fijada en inf04/inf05).

Migración `V5__vencimiento_encoladas.sql`: índice parcial sobre `expira_en` de las `PENDIENTE`.

## Riesgos

- Una compra a mercado que espera toda la noche puede abrir con un salto mayor al 2 %; ms06 registra el sobregiro (comportamiento previo). Queda en el backlog.
- El saldo queda bloqueado mientras la orden espera; el usuario puede cancelarla para recuperarlo.
- Compatibilidad: órdenes encoladas antes del despliegue no tienen reserva ni `expira_en`; al liberarse reservan (como antes) y no vencen.

## Verificación

`./mvnw -B verify` (javac `-Xlint:all -Werror`, Checkstyle, PMD, JaCoCo): 60 pruebas sin fallas, 0 violaciones, 91 % de instrucciones. Pruebas nuevas: `VencimientoTest` (sábado, viernes, feriado, zona), `CapacidadTest` (margen, LIMIT, redondeo, sin saldo), `ClientesHttpTest` (calendario de ms02) y en `OrdenesIntegracionTest` (PostgreSQL real): reserva al encolar sin doble reserva al liberar, rechazo al encolar, reintento en cola, vencimiento con `OrdenCancelada`/`VENCIMIENTO` y liberación de la reserva, sin vencimiento con el mercado abierto, sin calendario de ms02, y `/ordenes/capacidad`.
