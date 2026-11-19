package co.edu.udistrital.accionesud.ordenes.orden.estado;

import co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden;
import java.util.Set;

public final class EnRevision extends EstadoBase {

    public EnRevision() {
        super(EstadoOrden.EN_REVISION, Set.of(EstadoOrden.PENDIENTE,
            EstadoOrden.CANCELADA,
            EstadoOrden.EXPIRADA));
    }
}
