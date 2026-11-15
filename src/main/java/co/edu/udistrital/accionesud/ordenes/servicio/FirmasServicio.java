package co.edu.udistrital.accionesud.ordenes.servicio;

import co.edu.udistrital.accionesud.ordenes.clientes.ServicioNoDisponibleException;
import co.edu.udistrital.accionesud.ordenes.dominio.ActorOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.DatosOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.LadoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.Orden;
import co.edu.udistrital.accionesud.ordenes.dominio.RechazoOrdenException;
import co.edu.udistrital.accionesud.ordenes.dominio.TipoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.Vigencia;
import co.edu.udistrital.accionesud.ordenes.eventos.EventoInvalidoException;
import co.edu.udistrital.accionesud.ordenes.eventos.EventoRecibido;
import co.edu.udistrital.accionesud.ordenes.eventos.EventosOrden;
import co.edu.udistrital.accionesud.ordenes.repositorio.OrdenRepositorio;
import co.edu.udistrital.accionesud.ordenes.repositorio.SagaRepositorio;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Órdenes firmadas por un comisionista (S7-08b · AUD-214 · escenario 6). ms12 decide quién
 * puede firmar por quién y publica {@code OrdenFirmada}; ms04 no conoce esas reglas: crea la
 * orden a nombre del cliente con el id que trae el evento, la deja en
 * FIRMADA_COMISIONISTA (actor ms12, el comisionista como responsable) y la mete en la misma
 * saga de cualquier orden (reserva en ms06, envío a ms05, cola si el mercado está cerrado).
 * El {@code comisionistaId} viaja en OrdenLista y OrdenEjecutada para que ms06 divida la
 * comisión.
 *
 * <p>Si la orden no se puede crear (sin fondos, acción deshabilitada…) igual queda
 * registrada, RECHAZADA con el motivo, para que el cliente y ms12 lo vean.
 */
@Service
public class FirmasServicio {

    private static final Logger LOG = LoggerFactory.getLogger(FirmasServicio.class);

    private final OrdenRepositorio ordenes;
    private final SagaRepositorio saga;
    private final OrdenEstadoServicio estados;
    private final PrevisualizacionServicio previsualizacion;
    private final OrdenServicio servicio;
    private final PlazoEncolado plazo;
    private final EventosOrden eventos;
    private final TransactionTemplate transaccion;
    private final Clock reloj;

    public FirmasServicio(OrdenRepositorio ordenes, SagaRepositorio saga, OrdenEstadoServicio estados,
            PrevisualizacionServicio previsualizacion, OrdenServicio servicio, PlazoEncolado plazo,
            EventosOrden eventos, PlatformTransactionManager transacciones, Clock reloj) {
        this.ordenes = ordenes;
        this.saga = saga;
        this.estados = estados;
        this.previsualizacion = previsualizacion;
        this.servicio = servicio;
        this.plazo = plazo;
        this.eventos = eventos;
        this.transaccion = new TransactionTemplate(transacciones);
        this.reloj = reloj;
    }

    /** Resultado para el log del consumidor. */
    public enum Resultado {
        REGISTRADA,
        RECHAZADA,
        REPETIDA
    }

    /**
     * Registra la orden del evento. Un evento repetido (misma {@code ordenId}) no hace nada.
     *
     * @throws EventoInvalidoException si al evento le faltan datos (va a la DLQ)
     * @throws ServicioNoDisponibleException si ms02, ms03 o ms06 no responden (se reintenta)
     */
    public Resultado registrar(EventoRecibido e) {
        UUID ordenId = e.uuid("ordenId");
        if (ordenes.existsById(ordenId)) {
            return Resultado.REPETIDA;
        }
        UUID usuario = e.uuid("usuarioId");
        UUID comisionista = e.uuid("comisionistaId");
        SolicitudOrden s = new SolicitudOrden(e.texto("ticker"), lado(e), tipo(e), e.decimal("cantidad"),
            e.decimalOpcional("precioLimite"), e.decimalOpcional("precioStop"), Boolean.TRUE);
        Previsualizacion p;
        try {
            p = previsualizacion.calcular(usuario, s);
            if (!p.suficiente()) {
                throw new RechazoOrdenException(RechazoOrdenException.FONDOS_INSUFICIENTES,
                    s.lado() == LadoOrden.COMPRA
                        ? "Saldo disponible insuficiente: USD " + p.disponible() + ", se necesitan USD "
                            + p.montoAReservar()
                        : "Acciones disponibles insuficientes: tiene " + p.disponible().stripTrailingZeros()
                            .toPlainString());
            }
        } catch (RechazoOrdenException rechazo) {
            rechazar(ordenId, usuario, comisionista, s, e, rechazo.getMessage());
            return Resultado.RECHAZADA;
        }
        Previsualizacion vista = p;
        Instant expiraEn = vista.mercadoAbierto() ? null : plazo.expiraEn(vista.mercadoCodigo(), reloj.instant());
        transaccion.executeWithoutResult(estado -> crear(ordenId, usuario, comisionista, s, vista, expiraEn, e));
        servicio.avanzar(ordenId);
        LOG.info("Orden {} firmada por el comisionista {} para {}: {} {} {}", ordenId, comisionista, usuario,
            s.lado(), s.cantidad(), vista.ticker());
        return Resultado.REGISTRADA;
    }

    private void crear(UUID ordenId, UUID usuario, UUID comisionista, SolicitudOrden s, Previsualizacion p,
            Instant expiraEn, EventoRecibido e) {
        Instant ahora = reloj.instant();
        Orden nueva = Orden.firmada(ordenId, new DatosOrden(usuario, p.ticker(), p.mercadoCodigo(), s.lado(),
            s.tipo(), Vigencia.DIA, s.cantidad(), s.precioLimite(), s.precioStop(), p.totalEstimado(), p.comision(),
            null), comisionista, ahora);
        if (expiraEn != null) {
            nueva.fijarVencimiento(expiraEn);
        }
        Orden orden = ordenes.saveAndFlush(nueva);
        estados.publicarCreacion(orden);
        eventos.creada(orden, !p.mercadoAbierto(), ahora);
        estados.cambiarEstado(ordenId, EstadoOrden.FIRMADA_COMISIONISTA, ActorOrden.MS12, comisionista.toString(),
            motivoFirma(e));
        saga.paso(ordenId, "RESERVAR", ahora);
        if (!p.mercadoAbierto()) {
            Instant apertura = p.proximaApertura() == null ? ahora.plus(Duration.ofHours(1)) : p.proximaApertura();
            saga.encolar(ordenId, p.mercadoCodigo(), ahora, apertura);
        }
    }

    private void rechazar(UUID ordenId, UUID usuario, UUID comisionista, SolicitudOrden s, EventoRecibido e,
            String motivo) {
        String mercado = e.textoOpcional("mercadoCodigo");
        if (mercado == null) {
            throw new EventoInvalidoException("OrdenFirmada " + ordenId + " rechazada sin mercadoCodigo: " + motivo);
        }
        transaccion.executeWithoutResult(estado -> {
            Instant ahora = reloj.instant();
            Orden orden = ordenes.saveAndFlush(Orden.firmada(ordenId, new DatosOrden(usuario,
                s.tickerNormalizado(), mercado, s.lado(), s.tipo(), Vigencia.DIA, s.cantidad(), s.precioLimite(),
                s.precioStop(), null, null, null), comisionista, ahora));
            estados.publicarCreacion(orden);
            estados.cambiarEstado(ordenId, EstadoOrden.RECHAZADA, ActorOrden.SISTEMA, "ms04",
                "Orden firmada por el comisionista rechazada: " + motivo);
            saga.paso(ordenId, "TERMINADA", ahora);
        });
        LOG.info("Orden firmada {} rechazada: {}", ordenId, motivo);
    }

    private static String motivoFirma(EventoRecibido e) {
        String origen = e.textoOpcional("origen");
        return "PLAN".equals(origen)
            ? "Firmada por el comisionista dentro de un plan aprobado por el cliente."
            : "Firmada por el comisionista dentro del monto de libre manejo autorizado por el cliente.";
    }

    private static LadoOrden lado(EventoRecibido e) {
        try {
            return LadoOrden.valueOf(e.texto("lado"));
        } catch (IllegalArgumentException ex) {
            throw new EventoInvalidoException("lado fuera del contrato", ex);
        }
    }

    private static TipoOrden tipo(EventoRecibido e) {
        String tipo = e.textoOpcional("tipoOrden");
        try {
            return tipo == null ? TipoOrden.MARKET : TipoOrden.valueOf(tipo);
        } catch (IllegalArgumentException ex) {
            throw new EventoInvalidoException("tipoOrden fuera del contrato", ex);
        }
    }
}
