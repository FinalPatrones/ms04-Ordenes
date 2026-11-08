package co.edu.udistrital.accionesud.ordenes.repositorio;

import co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.Orden;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrdenRepositorio extends JpaRepository<Orden, UUID>, JpaSpecificationExecutor<Orden> {

    Optional<Orden> findByUsuarioIdAndClaveIdempotencia(UUID usuarioId, String claveIdempotencia);

    Optional<Orden> findByIdAndUsuarioId(UUID id, UUID usuarioId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Orden o where o.usuarioId = :usuarioId and o.id = :id")
    Optional<Orden> findLockedByUsuarioIdAndId(@Param("usuarioId") UUID usuarioId, @Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Orden o where o.id = :id")
    Optional<Orden> findLockedById(@Param("id") UUID id);

    List<Orden> findByUsuarioIdOrderByCreadaEnDesc(UUID usuarioId, Pageable pagina);

    List<Orden> findByUsuarioIdAndEstadoInOrderByCreadaEnDesc(UUID usuarioId, Collection<EstadoOrden> estados,
            Pageable pagina);

    List<Orden> findByUsuarioIdAndTickerOrderByCreadaEnDesc(UUID usuarioId, String ticker, Pageable pagina);
}
