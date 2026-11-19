package co.edu.udistrital.accionesud.ordenes.orden.estado;

import co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden;
import java.util.Set;

public final class Rechazada extends EstadoBase {

    public Rechazada() {
        super(EstadoOrden.RECHAZADA, Set.of());
    }
}
