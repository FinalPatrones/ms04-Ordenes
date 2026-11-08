-- ms04 · Vencimiento de las órdenes en cola: la limpieza de medianoche busca las PENDIENTE
-- cuyo expira_en (columna de V3, ahora en uso) ya pasó.
CREATE INDEX ix_orden_vencimiento ON orden (expira_en)
    WHERE estado = 'PENDIENTE' AND expira_en IS NOT NULL;
