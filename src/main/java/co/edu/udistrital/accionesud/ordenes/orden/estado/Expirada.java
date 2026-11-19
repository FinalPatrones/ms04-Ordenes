package co.edu.udistrital.accionesud.ordenes.orden.estado;

import co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden;
import java.util.Set;

public final class Expirada extends EstadoBase {

    public Expirada() {
        super(EstadoOrden.EXPIRADA, Set.of());
    }
}
