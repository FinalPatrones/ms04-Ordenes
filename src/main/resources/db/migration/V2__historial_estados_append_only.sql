ALTER TABLE transicion_estado
    ADD COLUMN numero INTEGER;

WITH numeradas AS (
    SELECT id,
           ROW_NUMBER() OVER (PARTITION BY orden_id ORDER BY ocurrida_en, id) AS numero
    FROM transicion_estado
)
UPDATE transicion_estado t
SET numero = n.numero
FROM numeradas n
WHERE t.id = n.id;

ALTER TABLE transicion_estado
    ALTER COLUMN numero SET NOT NULL;

ALTER TABLE transicion_estado
    ADD CONSTRAINT uq_transicion_orden_numero UNIQUE (orden_id, numero),
    ADD CONSTRAINT ck_transicion_numero CHECK (numero > 0);

ALTER TABLE transicion_estado
    DROP CONSTRAINT IF EXISTS transicion_estado_orden_id_fkey;

ALTER TABLE transicion_estado
    ADD CONSTRAINT fk_transicion_orden
    FOREIGN KEY (orden_id) REFERENCES orden (id);

CREATE OR REPLACE FUNCTION rechazar_cambios_historial()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'El historial de estados es append-only';
END;
$$;

CREATE TRIGGER trg_transicion_estado_append_only
BEFORE UPDATE OR DELETE ON transicion_estado
FOR EACH ROW
EXECUTE FUNCTION rechazar_cambios_historial();
