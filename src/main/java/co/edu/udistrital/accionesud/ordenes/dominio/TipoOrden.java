package co.edu.udistrital.accionesud.ordenes.dominio;

/** Tipos de orden (tabla {@code tipo_orden}). En el Sprint 4 se operan MARKET y LIMIT. */
public enum TipoOrden {
    MARKET,
    LIMIT,
    STOP_LOSS,
    TAKE_PROFIT
}
