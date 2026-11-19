package co.edu.udistrital.accionesud.ordenes.orden.estado;

import co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden;
import java.util.Set;

public final class Pendiente extends EstadoBase {

    public Pendiente() {
        super(EstadoOrden.PENDIENTE, Set.of(EstadoOrden.FIRMADA_COMISIONISTA,
            EstadoOrden.ENVIADA,
            EstadoOrden.CANCELADA,
            EstadoOrden.RECHAZADA,
            EstadoOrden.EXPIRADA,
            EstadoOrden.EN_REVISION,
            EstadoOrden.DETENIDA));
    }
}
