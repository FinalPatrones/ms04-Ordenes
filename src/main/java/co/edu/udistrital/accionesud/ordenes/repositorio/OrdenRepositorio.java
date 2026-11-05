package co.edu.udistrital.accionesud.ordenes.repositorio;

import co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.Orden;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrdenRepositorio extends JpaRepository<Orden, UUID> {

    Optional<Orden> findByUsuarioIdAndClaveIdempotencia(UUID usuarioId, String claveIdempotencia);

    Optional<Orden> findByIdAndUsuarioId(UUID id, UUID usuarioId);

    List<Orden> findByUsuarioIdOrderByCreadaEnDesc(UUID usuarioId, Pageable pagina);

    List<Orden> findByUsuarioIdAndEstadoInOrderByCreadaEnDesc(UUID usuarioId, Collection<EstadoOrden> estados,
            Pageable pagina);

    List<Orden> findByUsuarioIdAndTickerOrderByCreadaEnDesc(UUID usuarioId, String ticker, Pageable pagina);
}
