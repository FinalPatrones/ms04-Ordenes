package co.edu.udistrital.accionesud.ordenes.servicio;

import co.edu.udistrital.accionesud.ordenes.dominio.ActorOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.Orden;
import co.edu.udistrital.accionesud.ordenes.eventos.EventoRecibido;
import co.edu.udistrital.accionesud.ordenes.repositorio.OrdenRepositorio;
import co.edu.udistrital.accionesud.ordenes.repositorio.SagaRepositorio;
import co.edu.udistrital.accionesud.ordenes.eventos.EventosOrden;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Efecto en ms04 de los eventos de ms05 y ms02, con inbox en la misma transacción:
 * <ul>
 *   <li>{@code OrdenEjecucionParcial}: registra la ejecución; ENVIADA → EN_EJECUCION.</li>
 *   <li>{@code OrdenEjecutada}: registra la última ejecución; → EJECUTADA.</li>
 *   <li>{@code OrdenRechazada}: ENVIADA → RECHAZADA (broker) o FALLIDA (falla de envío);
 *       si ya se ejecutó una parte, CANCELADA conservando lo ejecutado.</li>
 *   <li>{@code MercadoAbierto}: libera las encoladas de ese mercado.</li>
 *   <li>{@code HorarioMercadoCambiado} (ms02, AUD-171): las encoladas de ese mercado pasan a
 *       EN_REVISION; el usuario las reconfirma o las cancela.</li>
 * </ul>
 * Un evento de una orden ya terminada se ignora (no se garantiza el orden de llegada).
 */
@Service
public class EjecucionesServicio {

    private static final Logger LOG = LoggerFactory.getLogger(EjecucionesServicio.class);
    private static final String MS05 = "ms05";

    private final OrdenRepositorio ordenes;
    private final SagaRepositorio saga;
    private final OrdenEstadoServicio estados;
    private final Clock reloj;
    private final EventosOrden eventos;

    public EjecucionesServicio(
        OrdenRepositorio ordenes,
        SagaRepositorio saga,
        OrdenEstadoServicio estados,
        EventosOrden eventos,
        Clock reloj) {
        this.ordenes = ordenes;
        this.saga = saga;
        this.estados = estados;
        this.eventos = eventos;
        this.reloj = reloj;
    }

    /** Resultado para el log. */
    public enum Resultado {
        APLICADO,
        REPETIDO,
        IGNORADO
    }

    private Resultado cancelacionBrokerConfirmada(EventoRecibido e, Instant ahora) {
        Orden orden = ordenes.findLockedById(e.uuid("ordenId")).orElse(null);

        if (orden == null || orden.getEstado().esFinal()) {
            return Resultado.IGNORADO;
        }

        if (orden.getEstado() != EstadoOrden.ENVIADA
                && orden.getEstado() != EstadoOrden.EN_EJECUCION) {
            return Resultado.IGNORADO;
        }

        BigDecimal ejecutada = e.decimal("cantidadEjecutada");

        boolean remanente = ejecutada.signum() > 0
                || orden.getEstado() == EstadoOrden.EN_EJECUCION;

        Orden cancelada = remanente
                ? estados.cancelarRemanente(
                        orden.getId(),
                        ActorOrden.MS05,
                        MS05,
                        "El broker confirmó la cancelación del remanente."
                )
                : estados.cancelarOrdenEnviada(
                        orden.getId(),
                        ActorOrden.MS05,
                        MS05,
                        "El broker confirmó la cancelación de la orden."
                );

        eventos.cancelada(cancelada, "USUARIO", ejecutada, ahora);
        saga.paso(orden.getId(), "TERMINADA", ahora);

        return Resultado.APLICADO;
    }


    @Transactional
    public Resultado procesar(EventoRecibido evento) {
        Instant ahora = reloj.instant();
        if (!saga.registrarInbox(evento.eventId(), evento.tipo(), ahora)) {
            return Resultado.REPETIDO;
        }
        return switch (evento.tipo()) {
            case "OrdenEjecucionParcial" -> ejecucion(evento, false, ahora);
            case "OrdenEjecutada" -> ejecucion(evento, true, ahora);
            case "OrdenRechazada" -> rechazo(evento, ahora);
            case "CancelacionBrokerConfirmada" -> cancelacionBrokerConfirmada(evento, ahora);
            case "MercadoAbierto" -> {
                LOG.info("MercadoAbierto {}: {} órdenes en cola liberadas", evento.texto("mercadoCodigo"),
                    saga.adelantar(evento.texto("mercadoCodigo"), ahora));
                yield Resultado.APLICADO;
            }
            case "HorarioMercadoCambiado" -> revision(evento);
            default -> Resultado.IGNORADO;
        };
    }

    /**
     * El horario del mercado cambió (feriado, horario especial, contingencia o cambio regular): las
     * órdenes que esperan en cola se calcularon con el horario anterior. Pasan a EN_REVISION, dejan
     * de liberarse solas y conservan lo apartado hasta que el usuario las reconfirme o las cancele
     * (o venzan). Solo las del mercado del evento.
     */
    private Resultado revision(EventoRecibido e) {
        String mercado = e.texto("mercadoCodigo");
        String motivo = motivoRevision(mercado, e);
        int n = 0;
        for (java.util.UUID ordenId : saga.encoladasDelMercado(mercado)) {
            estados.cambiarEstado(ordenId, EstadoOrden.EN_REVISION, ActorOrden.MS02, "ms02", motivo);
            n++;
        }
        LOG.info("HorarioMercadoCambiado {}: {} órdenes en cola pasaron a EN_REVISION", mercado, n);
        return n == 0 ? Resultado.IGNORADO : Resultado.APLICADO;
    }

    private static String motivoRevision(String mercado, EventoRecibido e) {
        String fecha = e.textoOpcional("fecha");
        String detalle = e.textoOpcional("motivo");
        String abre = e.textoOpcional("abreNuevo");
        String cierra = e.textoOpcional("cierraNuevo");
        StringBuilder texto = new StringBuilder(160).append("El mercado ").append(mercado).append(" cambió su horario");
        if (fecha != null) {
            texto.append(" del ").append(fecha);
        }
        texto.append(abre == null || cierra == null ? " (cerrado)" : " (" + abre + "–" + cierra + ")");
        if (detalle != null && !detalle.isBlank()) {
            texto.append(": ").append(detalle);
        }
        return texto.append(". Reconfirme o cancele la orden.").toString();
    }

    


    private Resultado ejecucion(EventoRecibido e, boolean ultima, Instant ahora) {
        Orden orden = ordenes.findById(e.uuid("ordenId")).orElse(null);
        if (orden == null) {
            return Resultado.IGNORADO;
        }
        if (orden.getEstado() == EstadoOrden.CANCELADA) {
            BigDecimal cantidadTardia = e.decimal("cantidadEjecutada");
            BigDecimal precioTardio = e.decimal("precioEjecucion");
            saga.registrarEjecucion(orden.getId(), e.eventId(), e.textoOpcional("ejecucionId"), cantidadTardia,
                precioTardio, instante(e.textoOpcional("ejecutadaEn"), ahora));
            return Resultado.APLICADO;
        }
        if (orden.getEstado().esFinal()) {
            return Resultado.IGNORADO;
        }
        BigDecimal cantidad = e.decimal("cantidadEjecutada");
        BigDecimal precio = e.decimal("precioEjecucion");
        saga.registrarEjecucion(orden.getId(), e.eventId(), e.textoOpcional("ejecucionId"), cantidad, precio,
            instante(e.textoOpcional("ejecutadaEn"), ahora));
        String detalle = cantidad.stripTrailingZeros().toPlainString() + " a USD " + precio.toPlainString();
        if (orden.getEstado() == EstadoOrden.ENVIADA) {
            estados.cambiarEstado(orden.getId(), EstadoOrden.EN_EJECUCION, ActorOrden.MS05, MS05,
                ultima ? "El broker aceptó la orden." : "Ejecución parcial: " + detalle + ".");
        }
        if (ultima) {
            estados.cambiarEstado(orden.getId(), EstadoOrden.EJECUTADA, ActorOrden.MS05, MS05,
                "Orden ejecutada; última ejecución " + detalle + ".");
            saga.paso(orden.getId(), "TERMINADA", ahora);
        } else {
            saga.paso(orden.getId(), "LIQUIDAR", ahora);
        }
        return Resultado.APLICADO;
    }


    private Resultado rechazo(EventoRecibido e, Instant ahora) {
        Orden orden = ordenes.findById(e.uuid("ordenId")).orElse(null);
        if (orden == null || orden.getEstado().esFinal()) {
            return Resultado.IGNORADO;
        }
        String motivo = e.textoOpcional("motivo");
        String texto = "Rechazada por el broker: " + (motivo == null ? "sin detalle" : motivo);
        if (orden.getEstado() == EstadoOrden.EN_EJECUCION) {
            estados.cancelarRemanente(orden.getId(), ActorOrden.MS05, MS05,
                "El broker cerró la orden con una parte ejecutada: " + (motivo == null ? "sin detalle" : motivo));
        } else if (orden.getEstado() == EstadoOrden.ENVIADA) {
            boolean envio = "ENVIO".equals(e.textoOpcional("origen"));
            estados.cambiarEstado(orden.getId(), envio ? EstadoOrden.FALLIDA : EstadoOrden.RECHAZADA,
                ActorOrden.MS05, MS05, envio ? "No se pudo enviar al broker: " + motivo : texto);
        } else {
            return Resultado.IGNORADO;
        }
        saga.paso(orden.getId(), "TERMINADA", ahora);
        return Resultado.APLICADO;
    }

    private static Instant instante(String texto, Instant porDefecto) {
        if (texto == null) {
            return porDefecto;
        }
        try {
            return Instant.parse(texto);
        } catch (DateTimeParseException e) {
            return porDefecto;
        }
    }
}
