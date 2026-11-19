package co.edu.udistrital.accionesud.ordenes.orden.estado;

import co.edu.udistrital.accionesud.ordenes.dominio.ActorOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.ContextoTransicionOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden;
import java.time.Instant;

/** Solicitud de transición interna; no cambia los eventos de RabbitMQ. */
public record EventoOrden(EstadoOrden destino, ActorOrden actor, String actorId, String motivo,
        Instant hora, ContextoTransicionOrden contexto) {

    public EventoOrden(EstadoOrden destino, ActorOrden actor, String actorId, String motivo, Instant hora) {
        this(destino, actor, actorId, motivo, hora, ContextoTransicionOrden.sinCondicionesEspeciales());
    }
}
