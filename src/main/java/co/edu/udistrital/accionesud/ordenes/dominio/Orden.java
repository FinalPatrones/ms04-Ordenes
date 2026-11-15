package co.edu.udistrital.accionesud.ordenes.dominio;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "orden")
public class Orden {

    @Id
    private UUID id;

    @Column(name = "usuario_id", nullable = false)
    private UUID usuarioId;

    @Column(nullable = false, length = 10)
    private String ticker;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private EstadoOrden estado;

    @Column(name = "creada_en", nullable = false)
    private Instant creadaEn;

    @Column(name = "actualizada_en", nullable = false)
    private Instant actualizadaEn;

    @Version
    private Long version;

    @Column(name = "comisionista_id")
    private UUID comisionistaId;

    @Column(name = "mercado_codigo", length = 10)
    private String mercadoCodigo;

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private LadoOrden lado;

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private TipoOrden tipo;

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private Vigencia vigencia;

    @Column(precision = 18, scale = 6)
    private BigDecimal cantidad;

    @Column(name = "precio_limite", precision = 18, scale = 4)
    private BigDecimal precioLimite;

    @Column(name = "precio_stop", precision = 18, scale = 4)
    private BigDecimal precioStop;

    @Column(name = "clave_idempotencia", length = 80)
    private String claveIdempotencia;

    @Column(name = "monto_estimado", precision = 18, scale = 2)
    private BigDecimal montoEstimado;

    @Column(name = "comision_estimada", precision = 18, scale = 2)
    private BigDecimal comisionEstimada;

    @Column(name = "reserva_id")
    private UUID reservaId;

    /** Solo en las órdenes en cola: si a esta hora sigue PENDIENTE, pasa a EXPIRADA. */
    @Column(name = "expira_en")
    private Instant expiraEn;

    @OneToMany(mappedBy = "orden", cascade = {CascadeType.PERSIST, CascadeType.MERGE})
    @OrderBy("numero ASC")
    private final List<TransicionEstado> transiciones = new ArrayList<>();

    protected Orden() {
    }

    private Orden(UUID id, UUID usuarioId, String ticker, Instant ahora) {
        this.id = id;
        this.usuarioId = Objects.requireNonNull(usuarioId, "usuarioId");
        this.ticker = validarTicker(ticker);
        this.estado = EstadoOrden.PENDIENTE;
        this.creadaEn = Objects.requireNonNull(ahora, "ahora");
        this.actualizadaEn = ahora;
    }

    public static Orden nueva(UUID usuarioId, String ticker, ActorOrden actor, String actorId,
            String motivo, Instant ahora) {
        Orden orden = new Orden(UUID.randomUUID(), usuarioId, ticker, ahora);
        orden.registrar(null, EstadoOrden.PENDIENTE, actor, actorId, motivo, ahora);
        return orden;
    }

    /** Orden confirmada por el usuario (S4-06, S4-09): queda PENDIENTE con su previsualización. */
    public static Orden crear(DatosOrden datos, Instant ahora) {
        Orden orden = new Orden(UUID.randomUUID(), datos.usuarioId(), datos.ticker(), ahora);
        orden.mercadoCodigo = Objects.requireNonNull(datos.mercadoCodigo(), "mercadoCodigo");
        orden.lado = Objects.requireNonNull(datos.lado(), "lado");
        orden.tipo = Objects.requireNonNull(datos.tipo(), "tipo");
        orden.vigencia = Objects.requireNonNull(datos.vigencia(), "vigencia");
        orden.cantidad = Objects.requireNonNull(datos.cantidad(), "cantidad");
        orden.precioLimite = datos.precioLimite();
        orden.precioStop = datos.precioStop();
        orden.montoEstimado = datos.montoEstimado();
        orden.comisionEstimada = datos.comisionEstimada();
        orden.claveIdempotencia = datos.claveIdempotencia();
        orden.registrar(null, EstadoOrden.PENDIENTE, ActorOrden.USUARIO, datos.usuarioId().toString(),
            "Orden confirmada por el usuario.", ahora);
        return orden;
    }

    /**
     * Orden que un comisionista firma a nombre de su cliente (escenario 6, AUD-214). El id lo
     * pone ms12 en {@code OrdenFirmada} (así un evento repetido no crea otra orden). Nace
     * PENDIENTE como cualquier orden; quien la recibe la pasa a FIRMADA_COMISIONISTA.
     */
    public static Orden firmada(UUID id, DatosOrden datos, UUID comisionistaId, Instant ahora) {
        Orden orden = new Orden(Objects.requireNonNull(id, "id"), datos.usuarioId(), datos.ticker(), ahora);
        orden.mercadoCodigo = Objects.requireNonNull(datos.mercadoCodigo(), "mercadoCodigo");
        orden.lado = Objects.requireNonNull(datos.lado(), "lado");
        orden.tipo = Objects.requireNonNull(datos.tipo(), "tipo");
        orden.vigencia = Objects.requireNonNull(datos.vigencia(), "vigencia");
        orden.cantidad = Objects.requireNonNull(datos.cantidad(), "cantidad");
        orden.precioLimite = datos.precioLimite();
        orden.precioStop = datos.precioStop();
        orden.montoEstimado = datos.montoEstimado();
        orden.comisionEstimada = datos.comisionEstimada();
        orden.comisionistaId = Objects.requireNonNull(comisionistaId, "comisionistaId");
        orden.registrar(null, EstadoOrden.PENDIENTE, ActorOrden.MS12, comisionistaId.toString(),
            "Orden creada por el comisionista a nombre del cliente.", ahora);
        return orden;
    }

    /** Orden en cola: vence si no sale de la cola antes de {@code instante}. */
    public void fijarVencimiento(Instant instante) {
        this.expiraEn = Objects.requireNonNull(instante, "instante");
    }

    /** ms06 confirmó la reserva de la saga. */
    public void asignarReserva(UUID reserva) {
        this.reservaId = Objects.requireNonNull(reserva, "reserva");
    }

    public TransicionEstado cambiarEstado(EstadoOrden siguiente, ActorOrden actor, String actorId,
            String motivo, Instant ahora) {
        return cambiarEstado(siguiente, actor, actorId, motivo, ahora,
            ContextoTransicionOrden.sinCondicionesEspeciales());
    }

    public TransicionEstado cambiarEstado(EstadoOrden siguiente, ActorOrden actor, String actorId,
            String motivo, Instant ahora, ContextoTransicionOrden contexto) {
        EstadoOrden anterior = estado;
        if (!TransicionesOrden.permite(anterior, siguiente)) {
            throw new TransicionInvalidaException(anterior, siguiente);
        }
        validarCondicionesEspeciales(anterior, siguiente, contexto);
        estado = siguiente;
        actualizadaEn = Objects.requireNonNull(ahora, "ahora");
        return registrar(anterior, siguiente, actor, actorId, motivo, ahora);
    }

    private static void validarCondicionesEspeciales(EstadoOrden anterior, EstadoOrden siguiente,
            ContextoTransicionOrden contexto) {
        Objects.requireNonNull(contexto, "contexto");
        if (siguiente != EstadoOrden.CANCELADA) {
            return;
        }
        if (anterior == EstadoOrden.ENVIADA) {
            validarCancelacionEnviada(contexto);
        }
        if (anterior == EstadoOrden.EN_EJECUCION && !contexto.remanenteConservado()) {
            throw new TransicionInvalidaException(
                "La cancelación EN_EJECUCION debe conservar el remanente de la orden");
        }
    }

    private static void validarCancelacionEnviada(ContextoTransicionOrden contexto) {
        if (!contexto.estadoBrokerVerificado()) {
            throw new TransicionInvalidaException(
                "No se puede cancelar una orden ENVIADA sin verificar el estado del broker");
        }
        if (contexto.brokerAcepto() && !contexto.cancelacionSinEjecuciones()) {
            throw new TransicionInvalidaException(
                "No se puede cancelar una orden ENVIADA después de la aceptación del broker");
        }
    }

    private TransicionEstado registrar(EstadoOrden anterior, EstadoOrden siguiente, ActorOrden actor,
            String actorId, String motivo, Instant ahora) {
        TransicionEstado transicion = new TransicionEstado(this, transiciones.size() + 1, anterior, siguiente,
            actor, actorId, validarMotivo(motivo), ahora);
        transiciones.add(transicion);
        return transicion;
    }

    private static String validarTicker(String ticker) {
        if (ticker == null || ticker.isBlank() || ticker.length() > 10) {
            throw new IllegalArgumentException("ticker");
        }
        return ticker;
    }

    private static String validarMotivo(String motivo) {
        if (motivo == null || motivo.isBlank() || motivo.length() > 500) {
            throw new IllegalArgumentException("motivo");
        }
        return motivo;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUsuarioId() {
        return usuarioId;
    }

    public String getTicker() {
        return ticker;
    }

    public EstadoOrden getEstado() {
        return estado;
    }

    public Instant getCreadaEn() {
        return creadaEn;
    }

    public Instant getActualizadaEn() {
        return actualizadaEn;
    }

    public Long getVersion() {
        return version;
    }

    public UUID getComisionistaId() {
        return comisionistaId;
    }

    public String getMercadoCodigo() {
        return mercadoCodigo;
    }

    public LadoOrden getLado() {
        return lado;
    }

    public TipoOrden getTipo() {
        return tipo;
    }

    public Vigencia getVigencia() {
        return vigencia;
    }

    public BigDecimal getCantidad() {
        return cantidad;
    }

    public BigDecimal getPrecioLimite() {
        return precioLimite;
    }

    public BigDecimal getPrecioStop() {
        return precioStop;
    }

    public String getClaveIdempotencia() {
        return claveIdempotencia;
    }

    public BigDecimal getMontoEstimado() {
        return montoEstimado;
    }

    public BigDecimal getComisionEstimada() {
        return comisionEstimada;
    }

    public UUID getReservaId() {
        return reservaId;
    }

    public Instant getExpiraEn() {
        return expiraEn;
    }

    public List<TransicionEstado> getTransiciones() {
        return List.copyOf(transiciones);
    }
}
