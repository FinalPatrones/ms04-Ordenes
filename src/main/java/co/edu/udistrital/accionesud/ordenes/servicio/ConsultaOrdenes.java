package co.edu.udistrital.accionesud.ordenes.servicio;

import co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.Orden;
import co.edu.udistrital.accionesud.ordenes.dominio.OrdenNoEncontradaException;
import co.edu.udistrital.accionesud.ordenes.dominio.TransicionEstado;
import co.edu.udistrital.accionesud.ordenes.repositorio.OrdenRepositorio;
import co.edu.udistrital.accionesud.ordenes.repositorio.SagaRepositorio;
import co.edu.udistrital.accionesud.ordenes.web.OrdenDto;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Historial y detalle de las órdenes del usuario (siempre filtradas por su id). */
@Service
@Transactional(readOnly = true)
public class ConsultaOrdenes {

    private static final Set<EstadoOrden> PENDIENTES = EnumSet.of(EstadoOrden.PENDIENTE,
        EstadoOrden.FIRMADA_COMISIONISTA, EstadoOrden.ENVIADA, EstadoOrden.EN_EJECUCION, EstadoOrden.EN_REVISION,
        EstadoOrden.DETENIDA);

    private final OrdenRepositorio ordenes;
    private final SagaRepositorio saga;

    public ConsultaOrdenes(OrdenRepositorio ordenes, SagaRepositorio saga) {
        this.ordenes = ordenes;
        this.saga = saga;
    }

    public List<OrdenDto> historial(UUID usuarioId, EstadoOrden estado, String ticker, int pagina, int tamano) {
        PageRequest p = PageRequest.of(Math.max(0, pagina), Math.max(1, Math.min(tamano, 100)));
        List<Orden> lista;
        if (estado != null) {
            lista = ordenes.findByUsuarioIdAndEstadoInOrderByCreadaEnDesc(usuarioId, Set.of(estado), p);
        } else if (ticker != null && !ticker.isBlank()) {
            lista = ordenes.findByUsuarioIdAndTickerOrderByCreadaEnDesc(usuarioId,
                ticker.trim().toUpperCase(Locale.ROOT), p);
        } else {
            lista = ordenes.findByUsuarioIdOrderByCreadaEnDesc(usuarioId, p);
        }
        return lista.stream().map(this::aDto).toList();
    }

    public List<OrdenDto> pendientes(UUID usuarioId) {
        return ordenes.findByUsuarioIdAndEstadoInOrderByCreadaEnDesc(usuarioId, PENDIENTES, PageRequest.of(0, 100))
            .stream().map(this::aDto).toList();
    }

    public OrdenDto detalle(UUID usuarioId, UUID ordenId) {
        return dto(propia(usuarioId, ordenId));
    }

    public List<TransicionEstado> estados(UUID usuarioId, UUID ordenId) {
        return propia(usuarioId, ordenId).getTransiciones();
    }

    /** Recarga la orden en esta transacción (su historial es perezoso). */
    public OrdenDto dto(Orden o) {
        return aDto(ordenes.findById(o.getId()).orElse(o));
    }

    private OrdenDto aDto(Orden o) {
        return OrdenDto.de(o, saga.ejecutado(o.getId()), saga.liberarEn(o.getId()).orElse(null));
    }

    private Orden propia(UUID usuarioId, UUID ordenId) {
        return ordenes.findByIdAndUsuarioId(ordenId, usuarioId)
            .orElseThrow(() -> new OrdenNoEncontradaException(ordenId));
    }
}
