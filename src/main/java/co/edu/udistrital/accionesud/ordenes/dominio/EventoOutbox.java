package co.edu.udistrital.accionesud.ordenes.dominio;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "outbox")
public class EventoOutbox {

    @Id
    private UUID id;

    @Column(name = "agregado_tipo", nullable = false, length = 60)
    private String agregadoTipo;

    @Column(name = "agregado_id", nullable = false)
    private UUID agregadoId;

    @Column(name = "tipo_evento", nullable = false, length = 80)
    private String tipoEvento;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private String payload;

    @Column(name = "creado_en", nullable = false)
    private Instant creadoEn;

    @Column(name = "publicado_en")
    private Instant publicadoEn;

    protected EventoOutbox() {
    }

    public EventoOutbox(
            UUID id, String agregadoTipo, UUID agregadoId, String tipoEvento, String payload, Instant creadoEn) {
        this.id = id;
        this.agregadoTipo = agregadoTipo;
        this.agregadoId = agregadoId;
        this.tipoEvento = tipoEvento;
        this.payload = payload;
        this.creadoEn = creadoEn;
    }

    public UUID getId() {
        return id;
    }

    public String getAgregadoTipo() {
        return agregadoTipo;
    }

    public UUID getAgregadoId() {
        return agregadoId;
    }

    public String getTipoEvento() {
        return tipoEvento;
    }

    public String getPayload() {
        return payload;
    }

    public Instant getCreadoEn() {
        return creadoEn;
    }

    public Instant getPublicadoEn() {
        return publicadoEn;
    }
}
