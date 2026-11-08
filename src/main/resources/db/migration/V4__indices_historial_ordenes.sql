CREATE INDEX ix_orden_usuario_creada_id
    ON orden (usuario_id, creada_en DESC, id DESC);

CREATE INDEX ix_orden_usuario_estado_creada
    ON orden (usuario_id, estado, creada_en DESC);

CREATE INDEX ix_orden_usuario_ticker_creada
    ON orden (usuario_id, ticker, creada_en DESC);

CREATE INDEX ix_orden_usuario_tipo_lado_creada
    ON orden (usuario_id, tipo, lado, creada_en DESC);
