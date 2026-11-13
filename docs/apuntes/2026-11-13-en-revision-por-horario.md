# 2026-11-13 · Órdenes En Revisión por cambio de horario (S6-05, AUD-171)

Rama: `feat/ms04/ordenes/en-revision-por-horario`. Referencias: HU-18, RF-34. Depende de ms02 AUD-170 (PR #3, ya fusionado), que publica `HorarioMercadoCambiado`.

## Qué se hizo

- **Consumo de `HorarioMercadoCambiado`:**
  - **Efecto:** `EjecucionesServicio` pasa a `EN_REVISION` (actor `MS02`) las órdenes **PENDIENTE que siguen en cola** (`orden_encolada.liberada_en IS NULL`) del mercado del evento (`mercadoCodigo`).
  - **Motivo:** se arma con la fecha, la franja nueva y el motivo de ms02, por ejemplo: "El mercado NASDAQ cambió su horario del 2026-11-27 (cerrado): Día de Acción de Gracias. Reconfirme o cancele la orden."
  - **Aviso:** cada cambio publica `OrdenEstadoCambiado`, así que ms08 avisa y ms13 actualiza la pantalla.
- **Fuera de la cola:** una orden `EN_REVISION` no se libera aunque el mercado abra, porque el programador solo libera las PENDIENTE.
- **`POST /ordenes/{id}/reconfirmar`** (`RevisionServicio`): consulta a ms02 el estado con el horario nuevo, fuera de la transacción.
  - Con la fila bloqueada, la orden pasa de `EN_REVISION` a `PENDIENTE` y la cola se reprograma a la próxima apertura (o a ya, si está abierto).
  - Conserva la reserva y el vencimiento.
  - Si la orden no está en revisión: 409 `NO_EN_REVISION`. Si ms02 no responde: 503 y la orden sigue `EN_REVISION`.
- **Cancelar:** `POST /ordenes/{id}/cancelar` acepta `EN_REVISION` (el mismo camino que una orden en cola), publica `OrdenCancelada` y libera la reserva en ms06.
- **Vencimiento:** una orden `EN_REVISION` que nadie resuelve vence a los 2 días hábiles como cualquier orden en cola (`vencidas` incluye `EN_REVISION`).

## Decisiones

- **Qué órdenes se afectan:** todas las que esperan en cola en ese mercado, no solo las que se liberan el día de `fecha`. Es la opción segura: la hora de liberación se calculó con el horario anterior y el usuario decide. Queda en el backlog afinarlo por fecha.
- **Qué no se afecta:** las ya enviadas al broker siguen su curso, y las PENDIENTE sin cola (con el mercado abierto, reintentando la reserva) no se tocan.
- **Servicio aparte:** la reconfirmación va en `RevisionServicio` y no en `OrdenServicio`, para no sumar un duodécimo parámetro a su constructor.

## Verificación

- **`make calidad`** (`./mvnw verify`): `javac -Werror`, Checkstyle con 0 violaciones, PMD sin hallazgos, **77 pruebas** en verde (PostgreSQL 17 en Testcontainers) y cobertura de líneas de 87,9 %, con `RevisionServicio` al 100 %.
- **Pruebas nuevas en `OrdenesIntegracionTest`:**
  - **Cambio de horario:**
    - solo afecta a ese mercado;
    - la orden aparece en `GET /ordenes?estado=EN_REVISION` con el motivo;
    - no se libera al abrir;
    - un segundo evento sin órdenes no hace nada.
  - **Reconfirmar:**
    - con el mercado cerrado vuelve a la cola con la nueva apertura y luego se envía con la misma reserva;
    - con el mercado abierto se envía en la siguiente vuelta;
    - responde 409 si la orden no está en revisión, 404 si es de otro usuario y 503 si ms02 no responde.
  - **Cancelar y vencer:** cancelar desde `EN_REVISION` devuelve lo apartado, y una orden en revisión sin resolver vence.
- **Postman** (`postman/ms04-revision.postman_collection.json`): contra ms04 sobre PostgreSQL 18, **5/5** aserciones (bandeja vacía, 404, 401 y la ruta en la OpenAPI).
