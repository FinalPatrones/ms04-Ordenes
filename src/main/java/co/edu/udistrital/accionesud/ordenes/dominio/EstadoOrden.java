package co.edu.udistrital.accionesud.ordenes.dominio;

import java.util.EnumSet;
import java.util.Set;

public enum EstadoOrden {
    PENDIENTE,
    FIRMADA_COMISIONISTA,
    ENVIADA,
    EN_EJECUCION,
    EJECUTADA,
    CANCELADA,
    RECHAZADA,
    EXPIRADA,
    EN_REVISION,
    FALLIDA,
    DETENIDA;

    private static final Set<EstadoOrden> FINALES =
        EnumSet.of(EJECUTADA, CANCELADA, RECHAZADA, EXPIRADA, FALLIDA);

    public boolean esFinal() {
        return FINALES.contains(this);
    }
}
