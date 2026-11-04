package co.edu.udistrital.accionesud.ordenes.web;

import co.edu.udistrital.accionesud.ordenes.dominio.ActorOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.TransicionEstado;
import java.time.Instant;

public record TransicionEstadoDto(
        int numero,
        EstadoOrden estadoAnterior,
        EstadoOrden estadoNuevo,
        ActorOrden actor,
        String actorId,
        String motivo,
        Instant ocurridaEn) {

    public static TransicionEstadoDto desde(TransicionEstado transicion) {
        return new TransicionEstadoDto(
            transicion.getNumero(),
            transicion.getEstadoAnterior(),
            transicion.getEstadoNuevo(),
            transicion.getActor(),
            transicion.getActorId(),
            transicion.getMotivo(),
            transicion.getOcurridaEn()
        );
    }
}
