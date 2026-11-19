package co.edu.udistrital.accionesud.ordenes.orden.estado;

import co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden;
import java.util.Set;

public final class Detenida extends EstadoBase {

    public Detenida() {
        super(EstadoOrden.DETENIDA, Set.of(EstadoOrden.PENDIENTE,
            EstadoOrden.CANCELADA));
    }
}
