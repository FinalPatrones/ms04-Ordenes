package co.edu.udistrital.accionesud.ordenes.orden.estado;

import co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden;
import java.util.Set;

public final class Ejecutada extends EstadoBase {

    public Ejecutada() {
        super(EstadoOrden.EJECUTADA, Set.of());
    }
}
