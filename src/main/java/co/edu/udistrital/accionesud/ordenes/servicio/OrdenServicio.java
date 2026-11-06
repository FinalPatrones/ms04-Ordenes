package co.edu.udistrital.accionesud.ordenes.servicio;

import co.edu.udistrital.accionesud.ordenes.clientes.Fondos;
import co.edu.udistrital.accionesud.ordenes.clientes.ServicioNoDisponibleException;
import co.edu.udistrital.accionesud.ordenes.dominio.ActorOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.DatosOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.LadoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.Orden;
import co.edu.udistrital.accionesud.ordenes.dominio.OrdenNoEncontradaException;
import co.edu.udistrital.accionesud.ordenes.dominio.RechazoOrdenException;
import co.edu.udistrital.accionesud.ordenes.dominio.Vigencia;
import co.edu.udistrital.accionesud.ordenes.eventos.EventosOrden;
import co.edu.udistrital.accionesud.ordenes.repositorio.OrdenRepositorio;
import co.edu.udistrital.accionesud.ordenes.repositorio.SagaRepositorio;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Saga orquestada de compra y venta (S4-06 · S4-09 · CU-02 · CU-10):
 * <ol>
 *   <li>El usuario confirma: la orden queda PENDIENTE (OrdenCreada). Con el mercado cerrado
 *       y la confirmación del usuario, queda en cola en db01 hasta la apertura.</li>
 *   <li>Reserva síncrona en ms06 (fondos o acciones). Si no alcanza: RECHAZADA. Si ms06 no
 *       responde: se reintenta (programador) hasta {@code ms04.saga.intentos} veces.</li>
 *   <li>ENVIADA y {@code OrdenLista} para ms05, en la misma transacción (outbox).</li>
 *   <li>ms05 informa ejecuciones o el rechazo (ver {@link EjecucionesServicio}); ms06
 *       liquida o compensa con los mismos eventos.</li>
 * </ol>
 * Las llamadas HTTP van fuera de las transacciones; cada paso guarda su estado en
 * {@code saga_orden}, así que una caída en medio retoma donde quedó (la reserva es
 * idempotente por {@code ordenId}).
 */
@Service
public class OrdenServicio {

    private static final Logger LOG = LoggerFactory.getLogger(OrdenServicio.class);
    private static final String SISTEMA = "ms04";

    private final OrdenRepositorio ordenes;
    private final SagaRepositorio saga;
    private final OrdenEstadoServicio estados;
    private final PrevisualizacionServicio previsualizacion;
    private final Fondos fondos;
    private final EventosOrden eventos;
    private final TransactionTemplate transaccion;
    private final Clock reloj;
    private final int intentosMaximos;

    public OrdenServicio(OrdenRepositorio ordenes, SagaRepositorio saga, OrdenEstadoServicio estados,
            PrevisualizacionServicio previsualizacion, Fondos fondos, EventosOrden eventos,
            PlatformTransactionManager transacciones, Clock reloj,
            @Value("${ms04.saga.intentos:5}") int intentosMaximos) {
        this.ordenes = ordenes;
        this.saga = saga;
        this.estados = estados;
        this.previsualizacion = previsualizacion;
        this.fondos = fondos;
        this.eventos = eventos;
        this.transaccion = new TransactionTemplate(transacciones);
        this.reloj = reloj;
        this.intentosMaximos = intentosMaximos;
    }

    /** Crea la orden; con la misma clave de idempotencia devuelve la ya creada (doble clic). */
    public Orden crear(UUID usuarioId, SolicitudOrden s, String clave) {
        String claveLimpia = clave == null || clave.isBlank() ? null : clave.trim();
        if (claveLimpia != null) {
            Optional<Orden> existente = ordenes.findByUsuarioIdAndClaveIdempotencia(usuarioId, claveLimpia);
            if (existente.isPresent()) {
                return existente.get();
            }
        }
        Previsualizacion p = previsualizacion.calcular(usuarioId, s);
        exigirQueSePuedaCrear(s, p);
        Orden orden = transaccion.execute(estado -> registrar(usuarioId, s, p, claveLimpia));
        if (p.mercadoAbierto()) {
            avanzar(orden.getId());
        }
        return ordenes.findById(orden.getId()).orElse(orden);
    }

    private static void exigirQueSePuedaCrear(SolicitudOrden s, Previsualizacion p) {
        if (!p.suficiente()) {
            throw s.lado() == LadoOrden.COMPRA
                ? new RechazoOrdenException(RechazoOrdenException.FONDOS_INSUFICIENTES,
                    "Saldo disponible insuficiente: USD " + p.disponible() + ", se necesitan USD " + p.montoAReservar())
                : new RechazoOrdenException(RechazoOrdenException.ACCIONES_INSUFICIENTES,
                    "Acciones disponibles insuficientes: tiene " + p.disponible().stripTrailingZeros().toPlainString());
        }
        if (!p.mercadoAbierto() && !s.encoladoConfirmado()) {
            throw new RechazoOrdenException(RechazoOrdenException.CONFIRMAR_ENCOLADO,
                "El mercado " + p.mercadoCodigo() + " está cerrado. Confirme para dejar la orden en cola hasta "
                    + (p.proximaApertura() == null ? "la próxima apertura" : p.proximaApertura().toString()));
        }
    }

    private Orden registrar(UUID usuarioId, SolicitudOrden s, Previsualizacion p, String clave) {
        Instant ahora = reloj.instant();
        Orden orden = ordenes.saveAndFlush(Orden.crear(new DatosOrden(usuarioId, p.ticker(), p.mercadoCodigo(),
            s.lado(), s.tipo(), Vigencia.DIA, s.cantidad(), s.precioLimite(), p.totalEstimado(), p.comision(),
            clave), ahora));
        estados.publicarCreacion(orden);
        eventos.creada(orden, !p.mercadoAbierto(), ahora);
        saga.paso(orden.getId(), "RESERVAR", ahora);
        if (!p.mercadoAbierto()) {
            Instant apertura = p.proximaApertura() == null ? ahora.plus(Duration.ofHours(1)) : p.proximaApertura();
            saga.encolar(orden.getId(), p.mercadoCodigo(), ahora, apertura);
        }
        LOG.info("Orden {} {} {} {} creada (encolada={})", orden.getId(), s.lado(), s.cantidad(), p.ticker(),
            !p.mercadoAbierto());
        return orden;
    }

    /**
     * Paso de reserva y envío. No hace nada si la orden ya no está PENDIENTE o sigue en cola.
     * Lo llaman la creación y el programador (encoladas liberadas y reintentos).
     */
    public void avanzar(UUID ordenId) {
        Orden orden = ordenes.findById(ordenId).orElseThrow(() -> new OrdenNoEncontradaException(ordenId));
        if (orden.getEstado() != EstadoOrden.PENDIENTE || saga.liberarEn(ordenId).isPresent()) {
            return;
        }
        UUID reserva;
        try {
            BigDecimal monto = previsualizacion.montoReserva(orden);
            reserva = fondos.reservar(orden.getId(), orden.getUsuarioId(), orden.getLado(), orden.getTicker(),
                orden.getMercadoCodigo(), orden.getCantidad(), monto);
        } catch (RechazoOrdenException e) {
            transaccion.executeWithoutResult(estado -> {
                estados.cambiarEstado(ordenId, EstadoOrden.RECHAZADA, ActorOrden.MS06, SISTEMA,
                    "Reserva rechazada por ms06: " + e.getMessage());
                saga.paso(ordenId, "TERMINADA", reloj.instant());
            });
            return;
        } catch (ServicioNoDisponibleException e) {
            fallo(ordenId, e.getMessage());
            return;
        }
        transaccion.executeWithoutResult(estado -> {
            Orden actual = ordenes.findById(ordenId).orElseThrow();
            actual.asignarReserva(reserva);
            estados.cambiarEstado(ordenId, EstadoOrden.ENVIADA, ActorOrden.SISTEMA, SISTEMA,
                "Reserva " + reserva + " confirmada por ms06; orden enviada a ms05.");
            eventos.lista(actual, reloj.instant());
            saga.paso(ordenId, "ENVIAR", reloj.instant());
        });
    }

    private void fallo(UUID ordenId, String error) {
        Instant ahora = reloj.instant();
        int intentos = transaccion.execute(estado -> saga.fallo(ordenId, error, ahora));
        LOG.warn("Saga de la orden {}: intento {} fallido ({})", ordenId, intentos, error);
        if (intentos >= intentosMaximos) {
            transaccion.executeWithoutResult(estado -> {
                estados.cambiarEstado(ordenId, EstadoOrden.RECHAZADA, ActorOrden.SISTEMA, SISTEMA,
                    "No fue posible reservar los fondos tras " + intentos + " intentos; intente de nuevo.");
                saga.paso(ordenId, "TERMINADA", ahora);
            });
        }
    }

    /** Cancela una orden del usuario que todavía no llegó al broker (PENDIENTE, incluida la encolada). */
    public Orden cancelar(UUID usuarioId, UUID ordenId) {
        Orden orden = ordenes.findByIdAndUsuarioId(ordenId, usuarioId)
            .orElseThrow(() -> new OrdenNoEncontradaException(ordenId));
        if (orden.getEstado() != EstadoOrden.PENDIENTE) {
            throw new RechazoOrdenException(RechazoOrdenException.NO_CANCELABLE,
                "La orden está " + orden.getEstado() + ": solo se cancela antes de enviarla al broker");
        }
        Orden cancelada = transaccion.execute(estado -> {
            Instant ahora = reloj.instant();
            Orden o = estados.cambiarEstado(ordenId, EstadoOrden.CANCELADA, ActorOrden.USUARIO,
                usuarioId.toString(), "Cancelada por el usuario.");
            saga.liberar(ordenId, ahora);
            saga.paso(ordenId, "TERMINADA", ahora);
            eventos.cancelada(o, "USUARIO", BigDecimal.ZERO, ahora);
            return o;
        });
        if (cancelada.getReservaId() != null) {
            fondos.liberar(cancelada.getReservaId());
        }
        return cancelada;
    }
}
