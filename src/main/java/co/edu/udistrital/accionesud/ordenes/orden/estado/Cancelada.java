package co.edu.udistrital.accionesud.ordenes.orden.estado;

import co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden;
import java.util.Set;

public final class Cancelada extends EstadoBase {

    public Cancelada() {
        super(EstadoOrden.CANCELADA, Set.of());
    }
}
