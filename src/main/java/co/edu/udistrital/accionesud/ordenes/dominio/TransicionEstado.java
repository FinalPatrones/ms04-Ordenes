package co.edu.udistrital.accionesud.ordenes.dominio;

import co.edu.udistrital.accionesud.ordenes.orden.estado.HistorialTransicion;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "transicion_estado")
public class TransicionEstado implements HistorialTransicion {

    @Id
    @Column(updatable = false)
    private UUID id;

    @Column(name = "numero", nullable = false, updatable = false)
    private int numero;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "orden_id", nullable = false, updatable = false)
    private Orden orden;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_anterior", length = 30, updatable = false)
    private EstadoOrden estadoAnterior;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_nuevo", nullable = false, length = 30, updatable = false)
    private EstadoOrden estadoNuevo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30, updatable = false)
    private ActorOrden actor;

    @Column(name = "actor_id", length = 80, updatable = false)
    private String actorId;

    @Column(nullable = false, length = 500, updatable = false)
    private String motivo;

    @Column(name = "ocurrida_en", nullable = false, updatable = false)
    private Instant ocurridaEn;

    protected TransicionEstado() {
    }

    public TransicionEstado(Orden orden, int numero, EstadoOrden estadoAnterior, EstadoOrden estadoNuevo,
            ActorOrden actor, String actorId, String motivo, Instant ocurridaEn) {
        this.id = UUID.randomUUID();
        this.orden = Objects.requireNonNull(orden, "orden");
        if (numero < 1) {
            throw new IllegalArgumentException("numero");
        }
        this.numero = numero;
        this.estadoAnterior = estadoAnterior;
        this.estadoNuevo = Objects.requireNonNull(estadoNuevo, "estadoNuevo");
        this.actor = Objects.requireNonNull(actor, "actor");
        this.actorId = actorId;
        this.motivo = Objects.requireNonNull(motivo, "motivo");
        this.ocurridaEn = Objects.requireNonNull(ocurridaEn, "ocurridaEn");
    }

    public UUID getId() {
        return id;
    }

    public int getNumero() {
        return numero;
    }

    public EstadoOrden getEstadoAnterior() {
        return estadoAnterior;
    }

    public EstadoOrden getEstadoNuevo() {
        return estadoNuevo;
    }

    @Override
    public ActorOrden getActor() {
        return actor;
    }

    @Override
    public String getActorId() {
        return actorId;
    }

    @Override
    public String getMotivo() {
        return motivo;
    }

    @Override
    public Instant getOcurridaEn() {
        return ocurridaEn;
    }
}
