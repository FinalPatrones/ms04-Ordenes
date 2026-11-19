package co.edu.udistrital.accionesud.ordenes.orden.estado;

import co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden;
import java.util.Set;

public final class FirmadaPorComisionista extends EstadoBase {

    public FirmadaPorComisionista() {
        super(EstadoOrden.FIRMADA_COMISIONISTA, Set.of(EstadoOrden.ENVIADA,
            EstadoOrden.CANCELADA,
            EstadoOrden.RECHAZADA,
            EstadoOrden.EXPIRADA,
            EstadoOrden.EN_REVISION,
            EstadoOrden.DETENIDA));
    }
}
