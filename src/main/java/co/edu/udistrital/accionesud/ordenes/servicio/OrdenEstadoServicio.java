package co.edu.udistrital.accionesud.ordenes.servicio;

import co.edu.udistrital.accionesud.ordenes.dominio.ActorOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.ContextoTransicionOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.Orden;
import co.edu.udistrital.accionesud.ordenes.dominio.OrdenNoEncontradaException;
import co.edu.udistrital.accionesud.ordenes.dominio.TransicionEstado;
import co.edu.udistrital.accionesud.ordenes.eventos.FabricaEventos;
import co.edu.udistrital.accionesud.ordenes.repositorio.OrdenRepositorio;
import co.edu.udistrital.accionesud.ordenes.repositorio.OutboxRepositorio;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrdenEstadoServicio {

    public static final String EVENTO_ESTADO_CAMBIADO = "OrdenEstadoCambiado";

    private final OrdenRepositorio ordenes;
    private final OutboxRepositorio outbox;
    private final FabricaEventos fabrica;
    private final Clock reloj;

    public OrdenEstadoServicio(OrdenRepositorio ordenes, OutboxRepositorio outbox,
            FabricaEventos fabrica, Clock reloj) {
        this.ordenes = ordenes;
        this.outbox = outbox;
        this.fabrica = fabrica;
        this.reloj = reloj;
    }

    @Transactional
    public Orden crear(UUID usuarioId, String ticker) {
        Instant ahora = reloj.instant();
        Orden orden = Orden.nueva(usuarioId, ticker, ActorOrden.USUARIO, usuarioId.toString(),
            "Creación de la orden.", ahora);
        return ordenes.save(orden);
    }

    @Transactional
    public Orden cambiarEstado(UUID ordenId, EstadoOrden nuevo, ActorOrden actor, String actorId, String motivo) {
        return cambiarEstado(ordenId, nuevo, actor, actorId, motivo,
            ContextoTransicionOrden.sinCondicionesEspeciales());
    }

    @Transactional
    public Orden cambiarEstado(UUID ordenId, EstadoOrden nuevo, ActorOrden actor, String actorId,
            String motivo, ContextoTransicionOrden contexto) {
        return cambiarEstadoInterno(ordenId, nuevo, actor, actorId, motivo, contexto);
    }

    @Transactional
    public Orden cancelarAntesDeAceptacion(UUID ordenId, ActorOrden actor, String actorId,
            String motivo) {
        return cambiarEstadoInterno(ordenId, EstadoOrden.CANCELADA, actor, actorId, motivo,
            ContextoTransicionOrden.antesDeAceptacionDelBroker());
    }

    @Transactional
    public Orden cancelarRemanente(UUID ordenId, ActorOrden actor, String actorId, String motivo) {
        return cambiarEstadoInterno(ordenId, EstadoOrden.CANCELADA, actor, actorId, motivo,
            ContextoTransicionOrden.cancelacionDeRemanente());
    }

    private Orden cambiarEstadoInterno(UUID ordenId, EstadoOrden nuevo, ActorOrden actor,
            String actorId, String motivo, ContextoTransicionOrden contexto) {
        Orden orden = buscar(ordenId);
        EstadoOrden anterior = orden.getEstado();
        Instant ahora = reloj.instant();
        orden.cambiarEstado(nuevo, actor, actorId, motivo, ahora, contexto);
        ordenes.save(orden);

        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("ordenId", orden.getId().toString());
        datos.put("usuarioId", orden.getUsuarioId().toString());
        datos.put("estadoAnterior", anterior == null ? null : anterior.name());
        datos.put("estadoNuevo", nuevo.name());
        datos.put("actor", actor.name());
        datos.put("actorId", actorId);
        datos.put("motivo", motivo);
        outbox.save(fabrica.nuevo(EVENTO_ESTADO_CAMBIADO, "Orden", orden.getId(), datos, ahora));
        return orden;
    }

    @Transactional(readOnly = true)
    public List<TransicionEstado> historial(UUID ordenId) {
        return buscar(ordenId).getTransiciones();
    }

    private Orden buscar(UUID ordenId) {
        return ordenes.findById(ordenId).orElseThrow(() -> new OrdenNoEncontradaException(ordenId));
    }
}
