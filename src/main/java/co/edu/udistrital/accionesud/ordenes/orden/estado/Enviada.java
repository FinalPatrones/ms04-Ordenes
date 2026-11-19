package co.edu.udistrital.accionesud.ordenes.orden.estado;

import co.edu.udistrital.accionesud.ordenes.dominio.ContextoTransicionOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden;
import java.util.Set;

public final class Enviada extends EstadoBase {

    public Enviada() {
        super(EstadoOrden.ENVIADA, Set.of(EstadoOrden.EN_EJECUCION,
            EstadoOrden.CANCELADA,
            EstadoOrden.RECHAZADA,
            EstadoOrden.FALLIDA));
    }

    @Override
    protected void validarCondiciones(EventoOrden evento) {
        if (evento.destino() != EstadoOrden.CANCELADA) {
            return;
        }
        ContextoTransicionOrden contexto = evento.contexto();
        if (!contexto.estadoBrokerVerificado()) {
            throw new TransicionInvalidaException(
                "No se puede cancelar una orden ENVIADA sin verificar el estado del broker");
        }
        if (contexto.brokerAcepto() && !contexto.cancelacionSinEjecuciones()) {
            throw new TransicionInvalidaException(
                "No se puede cancelar una orden ENVIADA después de la aceptación del broker");
        }
    }
}
