package co.edu.udistrital.accionesud.ordenes.orden.estado;

import co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden;
import java.util.Set;

public final class EnEjecucion extends EstadoBase {

    public EnEjecucion() {
        super(EstadoOrden.EN_EJECUCION, Set.of(EstadoOrden.EJECUTADA,
            EstadoOrden.CANCELADA,
            EstadoOrden.FALLIDA));
    }

    @Override
    protected void validarCondiciones(EventoOrden evento) {
        if (evento.destino() == EstadoOrden.CANCELADA && !evento.contexto().remanenteConservado()) {
            throw new TransicionInvalidaException(
                "La cancelación EN_EJECUCION debe conservar el remanente de la orden");
        }
    }
}
