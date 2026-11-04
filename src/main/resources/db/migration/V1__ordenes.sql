CREATE TABLE estado_orden (
    codigo      VARCHAR(30)  PRIMARY KEY,
    descripcion VARCHAR(160) NOT NULL
);

INSERT INTO estado_orden (codigo, descripcion) VALUES
    ('PENDIENTE', 'Orden creada, pendiente de firma o envío'),
    ('FIRMADA_COMISIONISTA', 'Orden firmada por el comisionista'),
    ('ENVIADA', 'Orden enviada al broker'),
    ('EN_EJECUCION', 'Orden en ejecución en el mercado'),
    ('EJECUTADA', 'Orden ejecutada completamente'),
    ('CANCELADA', 'Orden cancelada'),
    ('RECHAZADA', 'Orden rechazada'),
    ('EXPIRADA', 'Orden vencida sin ejecutarse'),
    ('EN_REVISION', 'Orden detenida para revisión'),
    ('FALLIDA', 'Orden fallida en el broker'),
    ('DETENIDA', 'Orden detenida por el usuario o el sistema');

CREATE TABLE orden (
    id             UUID         PRIMARY KEY,
    usuario_id     UUID         NOT NULL,
    ticker         VARCHAR(10)  NOT NULL,
    estado         VARCHAR(30)  NOT NULL REFERENCES estado_orden (codigo),
    creada_en      TIMESTAMPTZ  NOT NULL,
    actualizada_en TIMESTAMPTZ  NOT NULL,
    version        BIGINT       NOT NULL DEFAULT 0
);

CREATE INDEX ix_orden_usuario ON orden (usuario_id);

CREATE TABLE transicion_estado (
    id              UUID         PRIMARY KEY,
    orden_id        UUID         NOT NULL REFERENCES orden (id) ON DELETE CASCADE,
    estado_anterior VARCHAR(30)  REFERENCES estado_orden (codigo),
    estado_nuevo    VARCHAR(30)  NOT NULL REFERENCES estado_orden (codigo),
    actor           VARCHAR(30)  NOT NULL,
    actor_id        VARCHAR(80),
    motivo          VARCHAR(500) NOT NULL,
    ocurrida_en     TIMESTAMPTZ  NOT NULL,
    CONSTRAINT ck_transicion_cambio CHECK (estado_anterior IS NULL OR estado_anterior <> estado_nuevo)
);

CREATE INDEX ix_transicion_orden ON transicion_estado (orden_id, ocurrida_en);

CREATE TABLE outbox (
    id            UUID         PRIMARY KEY,
    agregado_tipo VARCHAR(60)  NOT NULL,
    agregado_id   UUID         NOT NULL,
    tipo_evento   VARCHAR(80)  NOT NULL,
    payload       JSONB        NOT NULL,
    creado_en     TIMESTAMPTZ  NOT NULL,
    publicado_en  TIMESTAMPTZ
);

CREATE INDEX ix_outbox_pendientes ON outbox (creado_en) WHERE publicado_en IS NULL;
