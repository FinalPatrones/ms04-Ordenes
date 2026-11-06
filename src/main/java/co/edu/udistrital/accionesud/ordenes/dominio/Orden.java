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

  @Id private UUID id;

  @Column(name = "usuario_id", nullable = false)
  private UUID usuarioId;

  @Column(nullable = false, length = 10)
  private String ticker;

  @Enumerated(EnumType.STRING)
  @Column(name = "tipo_orden", nullable = false, length = 30)
  private TipoOrden tipoOrden;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 10)
  private LadoOrden lado;

  @Column(nullable = false)
  private int cantidad;

  @Column(name = "precio_limite", precision = 19, scale = 8)
  private BigDecimal precioLimite;

  @Column(name = "precio_stop", precision = 19, scale = 8)
  private BigDecimal precioStop;

  @Column(name = "precio_referencia", precision = 19, scale = 8)
  private BigDecimal precioReferencia;

  @Column(name = "cotizacion_en")
  private Instant cotizacionEn;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 10)
  private VigenciaOrden vigencia;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 30)
  private EstadoOrden estado;

  @Column(name = "creada_en", nullable = false)
  private Instant creadaEn;

  @Column(name = "actualizada_en", nullable = false)
  private Instant actualizadaEn;

  @Version private Long version;

  @OneToMany(
      mappedBy = "orden",
      cascade = {CascadeType.PERSIST, CascadeType.MERGE})
  @OrderBy("numero ASC")
  private List<TransicionEstado> transiciones = new ArrayList<>();

  protected Orden() {}

  private Orden(
      UUID id,
      UUID usuarioId,
      String ticker,
      TipoOrden tipoOrden,
      LadoOrden lado,
      int cantidad,
      BigDecimal precioLimite,
      BigDecimal precioStop,
      VigenciaOrden vigencia,
      BigDecimal precioReferencia,
      Instant cotizacionEn,
      Instant ahora) {
    this.id = id;
    this.usuarioId = Objects.requireNonNull(usuarioId, "usuarioId");
    this.ticker = validarTicker(ticker);
    this.tipoOrden = Objects.requireNonNull(tipoOrden, "tipoOrden");
    this.lado = Objects.requireNonNull(lado, "lado");
    this.cantidad = validarCantidad(cantidad);
    this.precioLimite = validarPrecio(precioLimite, "precioLimite");
    this.precioStop = validarPrecio(precioStop, "precioStop");
    validarPrecios(tipoOrden, this.precioLimite, this.precioStop);
    this.vigencia = Objects.requireNonNull(vigencia, "vigencia");
    validarReferencia(precioReferencia, cotizacionEn);
    this.precioReferencia = precioReferencia;
    this.cotizacionEn = cotizacionEn;
    this.estado = EstadoOrden.PENDIENTE;
    this.creadaEn = Objects.requireNonNull(ahora, "ahora");
    this.actualizadaEn = ahora;
  }

  public static Orden nueva(
      UUID usuarioId,
      String ticker,
      ActorOrden actor,
      String actorId,
      String motivo,
      Instant ahora) {
    return nueva(
        usuarioId,
        ticker,
        TipoOrden.MERCADO,
        LadoOrden.COMPRA,
        1,
        null,
        null,
        VigenciaOrden.DIA,
        null,
        null,
        actor,
        actorId,
        motivo,
        ahora);
  }

  public static Orden nueva(
      UUID usuarioId,
      String ticker,
      TipoOrden tipoOrden,
      LadoOrden lado,
      int cantidad,
      BigDecimal precioLimite,
      BigDecimal precioStop,
      VigenciaOrden vigencia,
      ActorOrden actor,
      String actorId,
      String motivo,
      Instant ahora) {
    return nueva(
        usuarioId,
        ticker,
        tipoOrden,
        lado,
        cantidad,
        precioLimite,
        precioStop,
        vigencia,
        null,
        null,
        actor,
        actorId,
        motivo,
        ahora);
  }

  public static Orden nueva(
      UUID usuarioId,
      String ticker,
      TipoOrden tipoOrden,
      LadoOrden lado,
      int cantidad,
      BigDecimal precioLimite,
      BigDecimal precioStop,
      VigenciaOrden vigencia,
      BigDecimal precioReferencia,
      Instant cotizacionEn,
      ActorOrden actor,
      String actorId,
      String motivo,
      Instant ahora) {
    Orden orden =
        new Orden(
            UUID.randomUUID(),
            usuarioId,
            ticker,
            tipoOrden,
            lado,
            cantidad,
            precioLimite,
            precioStop,
            vigencia,
            precioReferencia,
            cotizacionEn,
            ahora);
    orden.registrar(null, EstadoOrden.PENDIENTE, actor, actorId, motivo, ahora);
    return orden;
  }

  public TransicionEstado cambiarEstado(
      EstadoOrden siguiente, ActorOrden actor, String actorId, String motivo, Instant ahora) {
    return cambiarEstado(
        siguiente,
        actor,
        actorId,
        motivo,
        ahora,
        ContextoTransicionOrden.sinCondicionesEspeciales());
  }

  public TransicionEstado cambiarEstado(
      EstadoOrden siguiente,
      ActorOrden actor,
      String actorId,
      String motivo,
      Instant ahora,
      ContextoTransicionOrden contexto) {
    EstadoOrden anterior = estado;
    if (!TransicionesOrden.permite(anterior, siguiente)) {
      throw new TransicionInvalidaException(anterior, siguiente);
    }
    validarCondicionesEspeciales(anterior, siguiente, contexto);
    estado = siguiente;
    actualizadaEn = Objects.requireNonNull(ahora, "ahora");
    return registrar(anterior, siguiente, actor, actorId, motivo, ahora);
  }

  private static void validarCondicionesEspeciales(
      EstadoOrden anterior, EstadoOrden siguiente, ContextoTransicionOrden contexto) {
    Objects.requireNonNull(contexto, "contexto");
    if (anterior == EstadoOrden.ENVIADA
        && siguiente == EstadoOrden.CANCELADA
        && !contexto.estadoBrokerVerificado()) {
      throw new TransicionInvalidaException(
          "No se puede cancelar una orden ENVIADA sin verificar el estado del broker");
    }
    if (anterior == EstadoOrden.ENVIADA
        && siguiente == EstadoOrden.CANCELADA
        && contexto.brokerAcepto()) {
      throw new TransicionInvalidaException(
          "No se puede cancelar una orden ENVIADA después de la aceptación del broker");
    }
    if (anterior == EstadoOrden.EN_EJECUCION
        && siguiente == EstadoOrden.CANCELADA
        && !contexto.remanenteConservado()) {
      throw new TransicionInvalidaException(
          "La cancelación EN_EJECUCION debe conservar el remanente de la orden");
    }
  }

  private TransicionEstado registrar(
      EstadoOrden anterior,
      EstadoOrden siguiente,
      ActorOrden actor,
      String actorId,
      String motivo,
      Instant ahora) {
    TransicionEstado transicion =
        new TransicionEstado(
            this,
            transiciones.size() + 1,
            anterior,
            siguiente,
            actor,
            actorId,
            validarMotivo(motivo),
            ahora);
    transiciones.add(transicion);
    return transicion;
  }

  private static String validarTicker(String ticker) {
    if (ticker == null || ticker.isBlank() || ticker.length() > 10) {
      throw new IllegalArgumentException("ticker");
    }
    return ticker;
  }

  private static int validarCantidad(int cantidad) {
    if (cantidad <= 0) {
      throw new IllegalArgumentException("La cantidad debe ser positiva");
    }
    return cantidad;
  }

  private static BigDecimal validarPrecio(BigDecimal precio, String nombre) {
    if (precio != null && precio.signum() <= 0) {
      throw new IllegalArgumentException(nombre + " debe ser positivo");
    }
    return precio;
  }

  private static void validarPrecios(
      TipoOrden tipoOrden, BigDecimal precioLimite, BigDecimal precioStop) {
    boolean tieneLimite = precioLimite != null;
    boolean tieneStop = precioStop != null;
    boolean valido =
        switch (tipoOrden) {
          case MERCADO -> !tieneLimite && !tieneStop;
          case LIMITE -> tieneLimite && !tieneStop;
          case STOP_LOSS, TAKE_PROFIT -> !tieneLimite && tieneStop;
        };
    if (!valido) {
      throw new IllegalArgumentException("Los precios no corresponden al tipo de orden");
    }
  }

  private static void validarReferencia(BigDecimal precioReferencia, Instant cotizacionEn) {
    if ((precioReferencia == null) != (cotizacionEn == null)) {
      throw new IllegalArgumentException(
          "precioReferencia y cotizacionEn deben estar ambos presentes o ausentes");
    }
    if (precioReferencia != null) {
      validarPrecio(precioReferencia, "precioReferencia");
    }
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

  public TipoOrden getTipoOrden() {
    return tipoOrden;
  }

  public LadoOrden getLado() {
    return lado;
  }

  public int getCantidad() {
    return cantidad;
  }

  public BigDecimal getPrecioLimite() {
    return precioLimite;
  }

  public BigDecimal getPrecioStop() {
    return precioStop;
  }

  public BigDecimal getPrecioReferencia() {
    return precioReferencia;
  }

  public Instant getCotizacionEn() {
    return cotizacionEn;
  }

  public VigenciaOrden getVigencia() {
    return vigencia;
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

  public List<TransicionEstado> getTransiciones() {
    return List.copyOf(transiciones);
  }
}
