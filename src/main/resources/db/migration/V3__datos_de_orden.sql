ALTER TABLE orden
    ADD COLUMN tipo_orden VARCHAR(30),
    ADD COLUMN lado VARCHAR(10),
    ADD COLUMN cantidad INTEGER,
    ADD COLUMN precio_limite NUMERIC(19, 8),
    ADD COLUMN precio_stop NUMERIC(19, 8),
    ADD COLUMN vigencia VARCHAR(10);

UPDATE orden
SET tipo_orden = 'MERCADO',
    lado = 'COMPRA',
    cantidad = 1,
    vigencia = 'DIA'
WHERE tipo_orden IS NULL;

ALTER TABLE orden
    ALTER COLUMN tipo_orden SET NOT NULL,
    ALTER COLUMN lado SET NOT NULL,
    ALTER COLUMN cantidad SET NOT NULL,
    ALTER COLUMN vigencia SET NOT NULL;

ALTER TABLE orden
    ADD CONSTRAINT ck_orden_cantidad_positiva CHECK (cantidad > 0),
    ADD CONSTRAINT ck_orden_precios_tipo CHECK (
        (tipo_orden = 'MERCADO' AND precio_limite IS NULL AND precio_stop IS NULL)
        OR (tipo_orden = 'LIMITE' AND precio_limite > 0 AND precio_stop IS NULL)
        OR (tipo_orden IN ('STOP_LOSS', 'TAKE_PROFIT') AND precio_limite IS NULL AND precio_stop > 0)
    );
