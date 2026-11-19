package co.edu.udistrital.accionesud.ordenes.orden.estado;

import co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden;
import java.util.Set;

public final class Fallida extends EstadoBase {

    public Fallida() {
        super(EstadoOrden.FALLIDA, Set.of());
    }
}
