ALTER TABLE orden
    ADD COLUMN precio_referencia NUMERIC(19, 8),
    ADD COLUMN cotizacion_en TIMESTAMPTZ;

ALTER TABLE orden
    ADD CONSTRAINT ck_orden_referencia_completa CHECK (
        (precio_referencia IS NULL AND cotizacion_en IS NULL)
        OR
        (
            precio_referencia IS NOT NULL
            AND precio_referencia > 0
            AND cotizacion_en IS NOT NULL
        )
    );