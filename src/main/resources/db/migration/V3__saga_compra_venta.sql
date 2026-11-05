-- ms04 · S4-05, S4-06, S4-09: datos de la orden, previsualización confirmada, encolado
-- fuera de horario, ejecuciones reportadas por ms05, estado de la saga e inbox.
-- Modelo: docs/EntidadRelación/ms04-Ordenes/persistencia.md del proyecto.

CREATE TABLE tipo_orden (
    codigo          VARCHAR(30)  PRIMARY KEY,
    descripcion     VARCHAR(120) NOT NULL,
    requiere_limite BOOLEAN      NOT NULL,
    requiere_stop   BOOLEAN      NOT NULL
);
INSERT INTO tipo_orden (codigo, descripcion, requiere_limite, requiere_stop) VALUES
    ('MARKET', 'A precio de mercado', FALSE, FALSE),
    ('LIMIT', 'Con precio límite', TRUE, FALSE),
    ('STOP_LOSS', 'Stop loss', FALSE, TRUE),
    ('TAKE_PROFIT', 'Toma de ganancias', TRUE, FALSE);

CREATE TABLE lado_orden (
    codigo      VARCHAR(30)  PRIMARY KEY,
    descripcion VARCHAR(120) NOT NULL
);
INSERT INTO lado_orden (codigo, descripcion) VALUES ('COMPRA', 'Compra'), ('VENTA', 'Venta');

CREATE TABLE vigencia (
    codigo      VARCHAR(30)  PRIMARY KEY,
    descripcion VARCHAR(120) NOT NULL
);
INSERT INTO vigencia (codigo, descripcion) VALUES
    ('DIA', 'Válida durante la sesión'), ('GTC', 'Hasta cancelar'), ('FECHA', 'Hasta una fecha');

ALTER TABLE orden
    ADD COLUMN comisionista_id    UUID,
    ADD COLUMN mercado_codigo     VARCHAR(10),
    ADD COLUMN lado               VARCHAR(30) REFERENCES lado_orden (codigo),
    ADD COLUMN tipo               VARCHAR(30) REFERENCES tipo_orden (codigo),
    ADD COLUMN vigencia           VARCHAR(30) REFERENCES vigencia (codigo),
    ADD COLUMN cantidad           NUMERIC(18,6) CHECK (cantidad > 0),
    ADD COLUMN precio_limite      NUMERIC(18,4) CHECK (precio_limite > 0),
    ADD COLUMN precio_stop        NUMERIC(18,4) CHECK (precio_stop > 0),
    ADD COLUMN clave_idempotencia VARCHAR(80),
    ADD COLUMN monto_estimado     NUMERIC(18,2),
    ADD COLUMN comision_estimada  NUMERIC(18,2),
    ADD COLUMN reserva_id         UUID,
    ADD COLUMN expira_en          TIMESTAMPTZ;

-- La clave de idempotencia evita duplicados por doble clic (por usuario).
CREATE UNIQUE INDEX uq_orden_idempotencia ON orden (usuario_id, clave_idempotencia)
    WHERE clave_idempotencia IS NOT NULL;
CREATE INDEX ix_orden_usuario_creada ON orden (usuario_id, creada_en DESC);

-- "Encolada" no es un estado: es una orden PENDIENTE con fila aquí (Tabla 5).
CREATE TABLE orden_encolada (
    orden_id       UUID        PRIMARY KEY REFERENCES orden (id),
    mercado_codigo VARCHAR(10) NOT NULL,
    confirmada_en  TIMESTAMPTZ NOT NULL,
    liberar_en     TIMESTAMPTZ NOT NULL,
    liberada_en    TIMESTAMPTZ
);
CREATE INDEX ix_encolada_pendiente ON orden_encolada (liberar_en) WHERE liberada_en IS NULL;

-- Ejecuciones (parciales o totales) que reporta ms05; la cantidad ejecutada es la suma.
CREATE TABLE ejecucion_orden (
    id           BIGSERIAL     PRIMARY KEY,
    orden_id     UUID          NOT NULL REFERENCES orden (id),
    event_id     UUID          NOT NULL UNIQUE,
    ejecucion_id VARCHAR(120),
    cantidad     NUMERIC(18,6) NOT NULL CHECK (cantidad >= 0),
    precio       NUMERIC(18,4) NOT NULL CHECK (precio > 0),
    ejecutada_en TIMESTAMPTZ   NOT NULL
);
CREATE INDEX ix_ejecucion_orden ON ejecucion_orden (orden_id);

CREATE TABLE paso_saga (
    codigo      VARCHAR(30)  PRIMARY KEY,
    descripcion VARCHAR(120) NOT NULL
);
INSERT INTO paso_saga (codigo, descripcion) VALUES
    ('RESERVAR', 'Reservar fondos o acciones en ms06'),
    ('ENVIAR', 'OrdenLista publicada; ms05 la envía al broker'),
    ('LIQUIDAR', 'Ejecución reportada; ms06 liquida'),
    ('COMPENSAR', 'Rechazada o cancelada; ms06 libera la reserva'),
    ('TERMINADA', 'Sin más pasos');

CREATE TABLE saga_orden (
    orden_id       UUID        PRIMARY KEY REFERENCES orden (id),
    paso           VARCHAR(30) NOT NULL REFERENCES paso_saga (codigo),
    intentos       SMALLINT    NOT NULL DEFAULT 0,
    ultimo_error   TEXT,
    actualizada_en TIMESTAMPTZ NOT NULL
);
CREATE INDEX ix_saga_paso ON saga_orden (paso, actualizada_en);

CREATE TABLE inbox (
    event_id     UUID        PRIMARY KEY,
    tipo_evento  VARCHAR(80) NOT NULL,
    recibido_en  TIMESTAMPTZ NOT NULL,
    procesado_en TIMESTAMPTZ
);
