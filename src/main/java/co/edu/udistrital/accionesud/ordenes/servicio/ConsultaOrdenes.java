package co.edu.udistrital.accionesud.ordenes.servicio;

import co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.LadoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.Orden;
import co.edu.udistrital.accionesud.ordenes.dominio.OrdenNoEncontradaException;
import co.edu.udistrital.accionesud.ordenes.dominio.TipoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.TransicionEstado;
import co.edu.udistrital.accionesud.ordenes.repositorio.OrdenRepositorio;
import co.edu.udistrital.accionesud.ordenes.repositorio.SagaRepositorio;
import co.edu.udistrital.accionesud.ordenes.web.OrdenDto;
import co.edu.udistrital.accionesud.ordenes.web.PaginaOrdenes;
import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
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

    public PaginaOrdenes historial(UUID usuarioId, EstadoOrden estado, String ticker, TipoOrden tipo, LadoOrden lado,
            Instant desde, Instant hasta, int pagina, int tamano) {
        int paginaNormalizada = Math.max(0, pagina);
        int tamanoNormalizado = Math.max(1, Math.min(tamano, 100));
        PageRequest solicitud = PageRequest.of(paginaNormalizada, tamanoNormalizado,
            Sort.by(Sort.Order.desc("creadaEn"), Sort.Order.desc("id")));
        Page<Orden> resultado = ordenes.findAll(filtro(usuarioId, estado, ticker, tipo, lado, desde, hasta), solicitud);
        List<Orden> contenido = resultado.getContent();
        List<UUID> ids = contenido.stream().map(Orden::getId).toList();
        Map<UUID, SagaRepositorio.Ejecutado> ejecutados = saga.ejecutados(ids);
        Map<UUID, Instant> liberaciones = saga.liberarEn(ids);
        Map<UUID, String> motivos = saga.ultimosMotivos(ids);
        return new PaginaOrdenes(contenido.stream().map(o -> OrdenDto.de(o,
            ejecutados.getOrDefault(o.getId(), new SagaRepositorio.Ejecutado(java.math.BigDecimal.ZERO, null)),
            liberaciones.get(o.getId()), motivos.get(o.getId()))).toList(), resultado.getNumber(),
            resultado.getSize(), resultado.getTotalElements(), resultado.getTotalPages());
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

    /** Las respuestas posteriores a una escritura deben leer db01, no la réplica. */
    @Transactional(readOnly = false)
    public OrdenDto dto(Orden o) {
        return aDto(ordenes.findById(o.getId()).orElse(o));
    }

    private Specification<Orden> filtro(UUID usuarioId, EstadoOrden estado, String ticker, TipoOrden tipo,
            LadoOrden lado, Instant desde, Instant hasta) {
        return (root, query, cb) -> {
            List<Predicate> condiciones = new ArrayList<>();
            condiciones.add(cb.equal(root.get("usuarioId"), usuarioId));

            if (estado != null) {
                condiciones.add(cb.equal(root.get("estado"), estado));
            }

            if (ticker != null && !ticker.isBlank()) {
                condiciones.add(cb.equal(root.get("ticker"), ticker.trim().toUpperCase(Locale.ROOT)));
            }

            if (tipo != null) {
                condiciones.add(cb.equal(root.get("tipo"), tipo));
            }

            if (lado != null) {
                condiciones.add(cb.equal(root.get("lado"), lado));
            }

            if (desde != null) {
                condiciones.add(cb.greaterThanOrEqualTo(root.get("creadaEn"), desde));
            }

            if (hasta != null) {
                condiciones.add(cb.lessThanOrEqualTo(root.get("creadaEn"), hasta));
            }

            return cb.and(condiciones.toArray(Predicate[]::new));
        };
    }

    private OrdenDto aDto(Orden o) {
        return OrdenDto.de(o, saga.ejecutado(o.getId()), saga.liberarEn(o.getId()).orElse(null));
    }

    private Orden propia(UUID usuarioId, UUID ordenId) {
        return ordenes.findByIdAndUsuarioId(ordenId, usuarioId)
            .orElseThrow(() -> new OrdenNoEncontradaException(ordenId));
    }
}
