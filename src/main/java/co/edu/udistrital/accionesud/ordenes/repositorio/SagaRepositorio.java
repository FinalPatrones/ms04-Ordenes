package co.edu.udistrital.accionesud.ordenes.repositorio;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Tablas de la saga con SQL explícito: {@code saga_orden}, {@code orden_encolada},
 * {@code ejecucion_orden} e {@code inbox}.
 */
@Repository
public class SagaRepositorio {

    private static final String ORDEN = "orden";
    private static final String AHORA = "ahora";

    private final JdbcClient jdbc;

    public SagaRepositorio(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    static OffsetDateTime fecha(Instant instante) {
        return instante.atOffset(ZoneOffset.UTC);
    }

    // ---------------------------------------------------------------- saga_orden

    public void paso(UUID ordenId, String paso, Instant ahora) {
        jdbc.sql("""
            INSERT INTO saga_orden (orden_id, paso, intentos, actualizada_en) VALUES (:orden, :paso, 0, :ahora)
            ON CONFLICT (orden_id) DO UPDATE SET paso = EXCLUDED.paso, intentos = 0, ultimo_error = NULL,
                actualizada_en = EXCLUDED.actualizada_en""")
            .param(ORDEN, ordenId).param("paso", paso).param(AHORA, fecha(ahora)).update();
    }

    /** Anota un intento fallido y devuelve cuántos lleva. */
    public int fallo(UUID ordenId, String error, Instant ahora) {
        return jdbc.sql("""
            UPDATE saga_orden SET intentos = intentos + 1, ultimo_error = :error, actualizada_en = :ahora
            WHERE orden_id = :orden RETURNING intentos""")
            .param("error", error).param(AHORA, fecha(ahora)).param(ORDEN, ordenId).query(Integer.class).single();
    }

    /** Cuántas órdenes vencidas se expiran por consulta (se repite hasta agotarlas). */
    public static final int LOTE_VENCIDAS = 100;

    /**
     * Órdenes PENDIENTE sin reserva cuya reserva falló por una falla técnica y deben
     * reintentarse, estén o no en cola (en cola también se aparta el saldo).
     */
    public List<UUID> reservasPorReintentar(Instant antesDe) {
        return jdbc.sql("""
            SELECT s.orden_id FROM saga_orden s JOIN orden o ON o.id = s.orden_id
            WHERE s.paso = 'RESERVAR' AND o.estado = 'PENDIENTE' AND o.reserva_id IS NULL
              AND s.actualizada_en < :antes
            ORDER BY s.actualizada_en LIMIT 20""")
            .param("antes", fecha(antesDe)).query(UUID.class).list();
    }

    // ---------------------------------------------------------------- orden_encolada

    /**
     * Órdenes PENDIENTE o EN_REVISION cuyo vencimiento ya pasó (solo las que entraron en cola lo
     * tienen). Una orden en revisión que nadie resuelve también vence y devuelve lo apartado.
     */
    public List<UUID> vencidas(Instant ahora) {
        return jdbc.sql("""
            SELECT id FROM orden WHERE estado IN ('PENDIENTE', 'EN_REVISION') AND expira_en IS NOT NULL
              AND expira_en <= :ahora
            ORDER BY expira_en LIMIT :lote""")
            .param(AHORA, fecha(ahora)).param("lote", LOTE_VENCIDAS).query(UUID.class).list();
    }

    public void encolar(UUID ordenId, String mercadoCodigo, Instant ahora, Instant liberarEn) {
        jdbc.sql("""
            INSERT INTO orden_encolada (orden_id, mercado_codigo, confirmada_en, liberar_en)
            VALUES (:orden, :mercado, :ahora, :liberar)""")
            .param(ORDEN, ordenId).param("mercado", mercadoCodigo).param(AHORA, fecha(ahora))
            .param("liberar", fecha(liberarEn)).update();
    }

    public Optional<Instant> liberarEn(UUID ordenId) {
        return jdbc.sql("SELECT liberar_en FROM orden_encolada WHERE orden_id = :orden AND liberada_en IS NULL")
            .param(ORDEN, ordenId).query(OffsetDateTime.class).optional().map(OffsetDateTime::toInstant);
    }

    /** Encoladas cuya hora de liberación llegó: (orden, mercado). */
    public List<String[]> encoladasListas(Instant ahora) {
        return jdbc.sql("""
            SELECT e.orden_id, e.mercado_codigo FROM orden_encolada e JOIN orden o ON o.id = e.orden_id
            WHERE e.liberada_en IS NULL AND e.liberar_en <= :ahora AND o.estado = 'PENDIENTE'
            ORDER BY e.liberar_en LIMIT 50""")
            .param(AHORA, fecha(ahora)).query((rs, n) -> new String[] {rs.getString(1), rs.getString(2)}).list();
    }

    /**
     * {@code HorarioMercadoCambiado} (AUD-171): las órdenes PENDIENTE que siguen en cola en ese
     * mercado. Las que ya se liberaron (enviadas al broker) no se tocan.
     */
    public List<UUID> encoladasDelMercado(String mercadoCodigo) {
        return jdbc.sql("""
            SELECT e.orden_id FROM orden_encolada e JOIN orden o ON o.id = e.orden_id
            WHERE e.mercado_codigo = :mercado AND e.liberada_en IS NULL AND o.estado = 'PENDIENTE'
            ORDER BY e.liberar_en""")
            .param("mercado", mercadoCodigo).query(UUID.class).list();
    }

    public void liberar(UUID ordenId, Instant ahora) {
        jdbc.sql("UPDATE orden_encolada SET liberada_en = :ahora WHERE orden_id = :orden AND liberada_en IS NULL")
            .param(AHORA, fecha(ahora)).param(ORDEN, ordenId).update();
    }

    public void reprogramar(UUID ordenId, Instant liberarEn) {
        jdbc.sql("UPDATE orden_encolada SET liberar_en = :liberar WHERE orden_id = :orden")
            .param("liberar", fecha(liberarEn)).param(ORDEN, ordenId).update();
    }

    /** {@code MercadoAbierto}: las encoladas de ese mercado se liberan en la siguiente vuelta. */
    public int adelantar(String mercadoCodigo, Instant ahora) {
        return jdbc.sql("""
            UPDATE orden_encolada SET liberar_en = :ahora
            WHERE mercado_codigo = :mercado AND liberada_en IS NULL AND liberar_en > :ahora""")
            .param(AHORA, fecha(ahora)).param("mercado", mercadoCodigo).update();
    }

    // ---------------------------------------------------------------- ejecucion_orden

    public void registrarEjecucion(UUID ordenId, UUID eventId, String ejecucionId, BigDecimal cantidad,
            BigDecimal precio, Instant ejecutadaEn) {
        jdbc.sql("""
            INSERT INTO ejecucion_orden (orden_id, event_id, ejecucion_id, cantidad, precio, ejecutada_en)
            VALUES (:orden, :evento, :ejecucion, :cantidad, :precio, :cuando)""")
            .param(ORDEN, ordenId).param("evento", eventId).param("ejecucion", ejecucionId)
            .param("cantidad", cantidad).param("precio", precio).param("cuando", fecha(ejecutadaEn)).update();
    }

    /** Cantidad ejecutada y precio promedio ponderado (nulo si no hay ejecuciones). */
    public Ejecutado ejecutado(UUID ordenId) {
        return jdbc.sql("""
            SELECT COALESCE(SUM(cantidad), 0),
                   CASE WHEN SUM(cantidad) > 0 THEN ROUND(SUM(cantidad * precio) / SUM(cantidad), 4) END
            FROM ejecucion_orden WHERE orden_id = :orden""")
            .param(ORDEN, ordenId).query((rs, n) -> new Ejecutado(rs.getBigDecimal(1), rs.getBigDecimal(2))).single();
    }

    /** Agrega las ejecuciones de toda una página en una sola consulta. */
    public java.util.Map<UUID, Ejecutado> ejecutados(Collection<UUID> ordenIds) {
        if (ordenIds.isEmpty()) {
            return java.util.Map.of();
        }

        return jdbc.sql("""
            SELECT orden_id, COALESCE(SUM(cantidad), 0),
                CASE WHEN SUM(cantidad) > 0 THEN ROUND(SUM(cantidad * precio) / SUM(cantidad), 4) END
            FROM ejecucion_orden WHERE orden_id IN (:ordenes)
            GROUP BY orden_id""")
            .param("ordenes", ordenIds)
            .query((rs, n) -> java.util.Map.entry(rs.getObject(1, UUID.class),
                new Ejecutado(rs.getBigDecimal(2), rs.getBigDecimal(3))))
            .list().stream().collect(java.util.stream.Collectors.toMap(
                java.util.Map.Entry::getKey,
                java.util.Map.Entry::getValue));
    }

    /** Obtiene el momento de liberación de las órdenes encoladas de una página. */
    public java.util.Map<UUID, Instant> liberarEn(Collection<UUID> ordenIds) {
        if (ordenIds.isEmpty()) {
            return java.util.Map.of();
        }

        return jdbc.sql("""
            SELECT orden_id, liberar_en FROM orden_encolada
            WHERE orden_id IN (:ordenes) AND liberada_en IS NULL""")
            .param("ordenes", ordenIds)
            .query((rs, n) -> java.util.Map.entry(rs.getObject(1, UUID.class),
                rs.getObject(2, OffsetDateTime.class).toInstant()))
            .list().stream().collect(java.util.stream.Collectors.toMap(
                java.util.Map.Entry::getKey,
                java.util.Map.Entry::getValue));
    }

    /** Obtiene solo el motivo de la transición más reciente de cada orden. */
    public java.util.Map<UUID, String> ultimosMotivos(Collection<UUID> ordenIds) {
        if (ordenIds.isEmpty()) {
            return java.util.Map.of();
        }

        return jdbc.sql("""
            SELECT orden_id, motivo FROM (
                SELECT orden_id, motivo,
                    ROW_NUMBER() OVER (PARTITION BY orden_id ORDER BY numero DESC) AS fila
                FROM transicion_estado WHERE orden_id IN (:ordenes)
            ) historial WHERE fila = 1""")
            .param("ordenes", ordenIds)
            .query((rs, n) -> new java.util.AbstractMap.SimpleEntry<>(
                rs.getObject(1, UUID.class), rs.getString(2)))
            .list().stream().collect(java.util.stream.Collectors.toMap(
                java.util.Map.Entry::getKey,
                java.util.Map.Entry::getValue));
    }


    /** Lo ejecutado de una orden. */
    public record Ejecutado(BigDecimal cantidad, BigDecimal precioPromedio) {
    }

    // ---------------------------------------------------------------- inbox

    public boolean registrarInbox(UUID eventId, String tipo, Instant ahora) {
        return jdbc.sql("""
            INSERT INTO inbox (event_id, tipo_evento, recibido_en, procesado_en) VALUES (:id, :tipo, :ahora, :ahora)
            ON CONFLICT (event_id) DO NOTHING""")
            .param("id", eventId).param("tipo", tipo).param(AHORA, fecha(ahora)).update() == 1;
    }
}
