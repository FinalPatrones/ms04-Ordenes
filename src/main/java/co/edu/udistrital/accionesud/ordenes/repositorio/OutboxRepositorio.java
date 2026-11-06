package co.edu.udistrital.accionesud.ordenes.repositorio;

import co.edu.udistrital.accionesud.ordenes.dominio.EventoOutbox;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface OutboxRepositorio extends JpaRepository<EventoOutbox, UUID> {

  @Query(
      value =
          """
        SELECT * FROM outbox
        WHERE publicado_en IS NULL
        ORDER BY creado_en
        LIMIT :lote
        FOR UPDATE SKIP LOCKED""",
      nativeQuery = true)
  List<EventoOutbox> tomarPendientes(int lote);

  @Modifying
  @Query("UPDATE EventoOutbox e SET e.publicadoEn = :ahora WHERE e.id IN :ids")
  int marcarPublicados(Collection<UUID> ids, Instant ahora);
}
