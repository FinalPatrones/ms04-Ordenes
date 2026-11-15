
package co.edu.udistrital.accionesud.ordenes.servicio;

import co.edu.udistrital.accionesud.ordenes.clientes.Fondos;
import co.edu.udistrital.accionesud.ordenes.clientes.Ms05Ordenes;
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
import java.util.List;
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
 *       y la confirmación del usuario, queda en cola en db01 hasta la apertura, con un
 *       vencimiento de {@code ms04.vencimiento.dias-habiles} días hábiles ({@link PlazoEncolado}).</li>
 *   <li>Reserva síncrona en ms06 (fondos o acciones) <b>al confirmar, también en cola</b>: el
 *       saldo queda apartado y no se puede encolar más de lo que se tiene. Si no alcanza:
 *       RECHAZADA. Si ms06 no responde: se reintenta (programador) hasta
 *       {@code ms04.saga.intentos} veces.</li>
 *   <li>Fuera de la cola: ENVIADA y {@code OrdenLista} para ms05, en la misma transacción
 *       (outbox). Una orden en cola se envía al liberarse, con la reserva que ya tiene.</li>
 *   <li>Si la cola no se libera a tiempo, a medianoche pasa a EXPIRADA y se devuelve lo
 *       apartado ({@code OrdenCancelada} con motivo {@code VENCIMIENTO}).</li>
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
    private final Ms05Ordenes ms05;
    private final PlazoEncolado plazo;
    private final EventosOrden eventos;
    private final TransactionTemplate transaccion;
    private final Clock reloj;
    private final int intentosMaximos;

    public OrdenServicio(OrdenRepositorio ordenes, SagaRepositorio saga, OrdenEstadoServicio estados,
            PrevisualizacionServicio previsualizacion, Fondos fondos, Ms05Ordenes ms05, PlazoEncolado plazo,
            EventosOrden eventos, PlatformTransactionManager transacciones, Clock reloj,
            @Value("${ms04.saga.intentos:5}") int intentosMaximos) {
        this.ordenes = ordenes;
        this.saga = saga;
        this.estados = estados;
        this.previsualizacion = previsualizacion;
        this.fondos = fondos;
        this.ms05 = ms05;
        this.plazo = plazo;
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
        // El calendario de ms02 se consulta fuera de la transacción (HTTP).
        Instant expiraEn = p.mercadoAbierto() ? null : plazo.expiraEn(p.mercadoCodigo(), reloj.instant());
        Orden orden = transaccion.execute(estado -> registrar(usuarioId, s, p, claveLimpia, expiraEn));
        // Abierta o en cola, se reserva ya: en cola el saldo queda apartado hasta la apertura.
        avanzar(orden.getId());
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

    private Orden registrar(UUID usuarioId, SolicitudOrden s, Previsualizacion p, String clave,
            Instant expiraEn) {
        Instant ahora = reloj.instant();
        Orden nueva = Orden.crear(new DatosOrden(usuarioId, p.ticker(), p.mercadoCodigo(),
            s.lado(), s.tipo(), Vigencia.DIA, s.cantidad(), s.precioLimite(), s.precioStop(),
            p.totalEstimado(), p.comision(),
            clave), ahora);
        if (expiraEn != null) {
            nueva.fijarVencimiento(expiraEn);
        }
        Orden orden = ordenes.saveAndFlush(nueva);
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
     * Paso de reserva y envío. Reserva si aún no tiene reserva (al confirmar, aunque esté en
     * cola) y envía solo si ya no está en cola. No hace nada si la orden ya no está PENDIENTE.
     * Lo llaman la creación y el programador (encoladas liberadas y reintentos).
     */
    public void avanzar(UUID ordenId) {
        Orden orden = ordenes.findById(ordenId).orElseThrow(() -> new OrdenNoEncontradaException(ordenId));
        if (orden.getEstado() != EstadoOrden.PENDIENTE && orden.getEstado() != EstadoOrden.FIRMADA_COMISIONISTA) {
            return;
        }
        boolean enCola = saga.liberarEn(ordenId).isPresent();
        UUID reserva = orden.getReservaId();
        if (reserva == null) {
            try {
                BigDecimal monto = previsualizacion.montoReserva(orden);
                reserva = fondos.reservar(orden.getId(), orden.getUsuarioId(), orden.getLado(), orden.getTicker(),
                    orden.getMercadoCodigo(), orden.getCantidad(), monto);
            } catch (RechazoOrdenException e) {
                transaccion.executeWithoutResult(estado -> {
                    Instant ahora = reloj.instant();
                    estados.cambiarEstado(ordenId, EstadoOrden.RECHAZADA, ActorOrden.MS06, SISTEMA,
                        "Reserva rechazada por ms06: " + e.getMessage());
                    saga.liberar(ordenId, ahora);
                    saga.paso(ordenId, "TERMINADA", ahora);
                });
                return;
            } catch (ServicioNoDisponibleException e) {
                fallo(ordenId, e.getMessage());
                return;
            }
        } else if (enCola) {
            return;
        }
        UUID reservada = reserva;
        transaccion.executeWithoutResult(estado -> {
            Orden actual = ordenes.findById(ordenId).orElseThrow();
            if (actual.getReservaId() == null) {
                actual.asignarReserva(reservada);
            }
            if (enCola) {
                // Saldo apartado; la orden espera la apertura. El paso sigue en RESERVAR, pero ya
                // no se reintenta (tiene reserva_id).
                saga.paso(ordenId, "RESERVAR", reloj.instant());
                return;
            }
            estados.cambiarEstado(ordenId, EstadoOrden.ENVIADA, ActorOrden.SISTEMA, SISTEMA,
                "Reserva " + reservada + " confirmada por ms06; orden enviada a ms05.");
            eventos.lista(actual, reloj.instant());
            saga.paso(ordenId, "ENVIAR", reloj.instant());
        });
    }

    /**
     * Pasa a EXPIRADA las órdenes PENDIENTE cuyo vencimiento llegó (las de la cola que no se
     * liberaron en el plazo) y devuelve lo apartado en ms06. Devuelve cuántas expiró.
     */
    public int expirarVencidas(Instant ahora) {
        int total = 0;
        int enLote;
        List<UUID> lote;
        do {
            lote = saga.vencidas(ahora);
            enLote = 0;
            for (UUID ordenId : lote) {
                if (expirar(ordenId, ahora)) {
                    enLote++;
                }
            }
            total += enLote;
            // Si un lote completo no avanzó (todas fallaron), se deja para la siguiente noche.
        } while (lote.size() == SagaRepositorio.LOTE_VENCIDAS && enLote > 0);
        return total;
    }

    private boolean expirar(UUID ordenId, Instant ahora) {
        Orden expirada;
        try {
            expirada = transaccion.execute(estado -> {
                Orden o = estados.cambiarEstado(ordenId, EstadoOrden.EXPIRADA, ActorOrden.SISTEMA, SISTEMA,
                    "Venció en cola: no se liberó en el plazo de días hábiles; se devuelve lo apartado.");
                saga.liberar(ordenId, ahora);
                saga.paso(ordenId, "TERMINADA", ahora);
                eventos.cancelada(o, "VENCIMIENTO", BigDecimal.ZERO, ahora);
                return o;
            });
        } catch (RuntimeException e) {
            LOG.error("No se pudo expirar la orden {}", ordenId, e);
            return false;
        }
        if (expirada != null && expirada.getReservaId() != null) {
            try {
                fondos.liberar(expirada.getReservaId());
            } catch (RuntimeException e) {
                // ms06 también la libera al consumir OrdenCancelada; no se reintenta aquí.
                LOG.warn("ms06 no liberó la reserva {} de la orden {}: {}", expirada.getReservaId(), ordenId,
                    e.getMessage());
            }
        }
        return true;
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

    /** Cancela una orden validando antes el estado real en ms05. */
    public Orden cancelar(UUID usuarioId, UUID ordenId) {
        Orden orden = ordenes.findByIdAndUsuarioId(ordenId, usuarioId)
            .orElseThrow(() -> new OrdenNoEncontradaException(ordenId));

        if (orden.getEstado() == EstadoOrden.PENDIENTE || orden.getEstado() == EstadoOrden.EN_REVISION) {
            return cancelarPendiente(usuarioId, ordenId);
        }
        if (orden.getEstado() == EstadoOrden.CANCELADA) {
            return orden;
        }

        validarEstadoLocalCancelacion(orden);

        Ms05Ordenes.EstadoExterno estadoCancelacion = cancelarEnBroker(ordenId);
        if (estadoCancelacion == null) {
            return orden;
        }

        return registrarCancelacionConfirmada(usuarioId, ordenId, estadoCancelacion);
    }

    /** Verifica que el estado local permita solicitar la cancelación al broker. */
    private void validarEstadoLocalCancelacion(Orden orden) {
        if (orden.getEstado() == EstadoOrden.EJECUTADA) {
            throw new RechazoOrdenException(RechazoOrdenException.NO_CANCELABLE,
                "La orden ya fue ejecutada completamente");
        }
        if (orden.getEstado() != EstadoOrden.ENVIADA && orden.getEstado() != EstadoOrden.EN_EJECUCION) {
            throw new RechazoOrdenException(RechazoOrdenException.NO_CANCELABLE,
                "La orden está " + orden.getEstado() + " y no puede cancelarse");
        }
    }

    /**
     * Consulta el estado externo y solicita la cancelación.
     * Devuelve null cuando el broker informa que la cancelación sigue pendiente.
     */
    private Ms05Ordenes.EstadoExterno cancelarEnBroker(UUID ordenId) {
        Ms05Ordenes.EstadoExterno estadoPrevio = ms05.estado(ordenId);

        if (estadoPrevio.pendiente()) {
            return null;
        }

        validarNoEjecutadaEnBroker(estadoPrevio.estado(),
            "La orden ya fue ejecutada completamente en el broker");

        if ("canceled".equalsIgnoreCase(estadoPrevio.estado())) {
            if (estadoPrevio.cancelacionSolicitada()) {
                return estadoPrevio;
            }
            throw new RechazoOrdenException(RechazoOrdenException.NO_CANCELABLE,
                "La orden ya fue cancelada externamente en el broker");
        }

        Ms05Ordenes.EstadoExterno resultado = ms05.cancelar(ordenId);

        if (resultado.pendiente()) {
            return null;
        }

        validarNoEjecutadaEnBroker(resultado.estado(),
            "La orden se ejecutó completamente antes de poder cancelarse");

        if (!resultado.confirmado()) {
            throw new ServicioNoDisponibleException("ms05 no confirmó la cancelación", null);
        }

        return resultado;
    }

    /** Rechaza la cancelación si el broker informa que la orden está completamente ejecutada. */
    private void validarNoEjecutadaEnBroker(String estado, String mensaje) {
        if ("filled".equalsIgnoreCase(estado)) {
            throw new RechazoOrdenException(RechazoOrdenException.NO_CANCELABLE, mensaje);
        }
    }

    /** Persiste la cancelación únicamente después de recibir la confirmación del broker. */
    private Orden registrarCancelacionConfirmada(UUID usuarioId, UUID ordenId,
            Ms05Ordenes.EstadoExterno estadoCancelacion) {
        return transaccion.execute(contexto ->
            aplicarCancelacionConfirmada(usuarioId, ordenId, estadoCancelacion));
    }

    /** Revalida el estado con bloqueo y registra la cancelación y su evento. */
    private Orden aplicarCancelacionConfirmada(UUID usuarioId, UUID ordenId,
            Ms05Ordenes.EstadoExterno estadoCancelacion) {
        Instant ahora = reloj.instant();
        Orden actual = ordenes.findLockedByUsuarioIdAndId(usuarioId, ordenId)
            .orElseThrow(() -> new OrdenNoEncontradaException(ordenId));

        if (actual.getEstado() == EstadoOrden.EJECUTADA) {
            throw new RechazoOrdenException(RechazoOrdenException.NO_CANCELABLE,
                "La orden fue ejecutada completamente y ya no puede cancelarse");
        }
        if (actual.getEstado() == EstadoOrden.CANCELADA) {
            return actual;
        }
        if (actual.getEstado() != EstadoOrden.ENVIADA && actual.getEstado() != EstadoOrden.EN_EJECUCION) {
            throw new RechazoOrdenException(RechazoOrdenException.NO_CANCELABLE,
                "La orden cambió de estado y ya no puede cancelarse");
        }

        BigDecimal ejecutada = saga.ejecutado(ordenId).cantidad()
            .max(estadoCancelacion.cantidadEjecutada());

        Orden cancelada = cancelarSegunEjecucion(actual, ordenId, usuarioId, ejecutada);
        eventos.cancelada(cancelada, "USUARIO", ejecutada, ahora);
        saga.paso(ordenId, "TERMINADA", ahora);
        return cancelada;
    }

    /** Conserva las ejecuciones y cancela la orden completa o únicamente su remanente. */
    private Orden cancelarSegunEjecucion(Orden actual, UUID ordenId, UUID usuarioId, BigDecimal ejecutada) {
        boolean tieneEjecucion = actual.getEstado() == EstadoOrden.EN_EJECUCION
            || ejecutada.signum() > 0;

        if (tieneEjecucion) {
            return estados.cancelarRemanente(ordenId, ActorOrden.USUARIO, usuarioId.toString(),
                "Remanente cancelado por el usuario después de la confirmación del broker.");
        }

        return estados.cancelarOrdenEnviada(ordenId, ActorOrden.USUARIO, usuarioId.toString(),
            "Orden cancelada por el usuario después de la confirmación del broker.");
    }

    private Orden cancelarPendiente(UUID usuarioId, UUID ordenId) {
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
