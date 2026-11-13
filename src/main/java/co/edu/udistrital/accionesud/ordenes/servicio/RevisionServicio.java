package co.edu.udistrital.accionesud.ordenes.servicio;

import co.edu.udistrital.accionesud.ordenes.clientes.Mercados;
import co.edu.udistrital.accionesud.ordenes.dominio.ActorOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.Orden;
import co.edu.udistrital.accionesud.ordenes.dominio.OrdenNoEncontradaException;
import co.edu.udistrital.accionesud.ordenes.dominio.RechazoOrdenException;
import co.edu.udistrital.accionesud.ordenes.repositorio.OrdenRepositorio;
import co.edu.udistrital.accionesud.ordenes.repositorio.SagaRepositorio;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Órdenes EN_REVISION por un cambio de horario del mercado (S6-05, AUD-171, HU-18, RF-34).
 * {@link EjecucionesServicio} las pone en revisión al consumir {@code HorarioMercadoCambiado};
 * aquí el usuario las reconfirma. Cancelarlas es {@code POST /ordenes/{id}/cancelar}, que libera
 * lo apartado como con una orden en cola.
 */
@Service
public class RevisionServicio {

    private final OrdenRepositorio ordenes;
    private final SagaRepositorio saga;
    private final OrdenEstadoServicio estados;
    private final Mercados mercados;
    private final TransactionTemplate transaccion;
    private final Clock reloj;

    public RevisionServicio(OrdenRepositorio ordenes, SagaRepositorio saga, OrdenEstadoServicio estados,
            Mercados mercados, PlatformTransactionManager transacciones, Clock reloj) {
        this.ordenes = ordenes;
        this.saga = saga;
        this.estados = estados;
        this.mercados = mercados;
        this.transaccion = new TransactionTemplate(transacciones);
        this.reloj = reloj;
    }

    /**
     * Vuelve a PENDIENTE en cola con la próxima apertura que da ms02 con el horario nuevo (o ya,
     * si el mercado está abierto; el programador la envía en su siguiente vuelta). Conserva lo
     * apartado y el vencimiento original. ms02 se consulta fuera de la transacción.
     */
    public Orden reconfirmar(UUID usuarioId, UUID ordenId) {
        Orden orden = ordenes.findByIdAndUsuarioId(ordenId, usuarioId)
            .orElseThrow(() -> new OrdenNoEncontradaException(ordenId));
        exigirEnRevision(orden);
        Mercados.EstadoMercado mercado = mercados.estado(orden.getMercadoCodigo());
        return transaccion.execute(estado -> {
            Instant ahora = reloj.instant();
            Orden actual = ordenes.findLockedByUsuarioIdAndId(usuarioId, ordenId)
                .orElseThrow(() -> new OrdenNoEncontradaException(ordenId));
            exigirEnRevision(actual);
            Instant liberar = mercado.abierto() || mercado.proximaApertura() == null
                ? ahora : mercado.proximaApertura();
            Orden reconfirmada = estados.cambiarEstado(ordenId, EstadoOrden.PENDIENTE, ActorOrden.USUARIO,
                usuarioId.toString(), mercado.abierto()
                    ? "Reconfirmada por el usuario; el mercado está abierto y se envía."
                    : "Reconfirmada por el usuario; espera en cola la próxima apertura.");
            saga.reprogramar(ordenId, liberar);
            return reconfirmada;
        });
    }

    private static void exigirEnRevision(Orden orden) {
        if (orden.getEstado() != EstadoOrden.EN_REVISION) {
            throw new RechazoOrdenException(RechazoOrdenException.NO_EN_REVISION,
                "La orden está " + orden.getEstado() + "; solo se reconfirma una orden EN_REVISION");
        }
    }
}
