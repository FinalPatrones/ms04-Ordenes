package co.edu.udistrital.accionesud.ordenes.servicio;

import co.edu.udistrital.accionesud.ordenes.dominio.ActorOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.ContextoTransicionOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.LadoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.Orden;
import co.edu.udistrital.accionesud.ordenes.dominio.OrdenNoEncontradaException;
import co.edu.udistrital.accionesud.ordenes.dominio.TipoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.TransicionEstado;
import co.edu.udistrital.accionesud.ordenes.dominio.VigenciaOrden;
import co.edu.udistrital.accionesud.ordenes.eventos.FabricaEventos;
import co.edu.udistrital.accionesud.ordenes.integracion.Ms03CotizacionCliente;
import co.edu.udistrital.accionesud.ordenes.repositorio.OrdenRepositorio;
import co.edu.udistrital.accionesud.ordenes.repositorio.OutboxRepositorio;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrdenEstadoServicio {

  public static final String EVENTO_CREADA = "OrdenCreada";
  public static final String EVENTO_ESTADO_CAMBIADO = "OrdenEstadoCambiado";

  private final OrdenRepositorio ordenes;
  private final OutboxRepositorio outbox;
  private final FabricaEventos fabrica;
  private final Clock reloj;
  private final Ms03CotizacionCliente cotizaciones;

  @Autowired
  public OrdenEstadoServicio(
      OrdenRepositorio ordenes,
      OutboxRepositorio outbox,
      FabricaEventos fabrica,
      Clock reloj,
      Ms03CotizacionCliente cotizaciones) {
    this.ordenes = ordenes;
    this.outbox = outbox;
    this.fabrica = fabrica;
    this.reloj = reloj;
    this.cotizaciones = cotizaciones;
  }

  @Transactional
  public Orden crear(UUID usuarioId, String ticker) {
    return crearOrden(
        usuarioId, ticker, TipoOrden.MERCADO, LadoOrden.COMPRA, 1, null, null, VigenciaOrden.DIA);
  }

  @Transactional
  public Orden crearOrden(
      UUID usuarioId,
      String ticker,
      TipoOrden tipoOrden,
      LadoOrden lado,
      int cantidad,
      BigDecimal precioLimite,
      BigDecimal precioStop,
      VigenciaOrden vigencia) {
    validarDatosLocales(
        usuarioId, ticker, tipoOrden, lado, cantidad, precioLimite, precioStop, vigencia);
    Ms03CotizacionCliente.CotizacionReferencia referencia = cotizaciones.consultar(ticker);
    Instant ahora = reloj.instant();
    Orden orden =
        Orden.nueva(
            usuarioId,
            ticker,
            tipoOrden,
            lado,
            cantidad,
            precioLimite,
            precioStop,
            vigencia,
            referencia.precio(),
            referencia.precioEn(),
            ActorOrden.USUARIO,
            usuarioId.toString(),
            "Creación de la orden.",
            ahora);
    ordenes.save(orden);

    Map<String, Object> datos = new LinkedHashMap<>();
    datos.put("ordenId", orden.getId().toString());
    datos.put("usuarioId", orden.getUsuarioId().toString());
    datos.put("ticker", orden.getTicker());
    datos.put("tipoOrden", orden.getTipoOrden().name());
    datos.put("lado", orden.getLado().name());
    datos.put("cantidad", orden.getCantidad());
    datos.put("precioLimite", orden.getPrecioLimite());
    datos.put("precioStop", orden.getPrecioStop());
    datos.put("precioReferencia", orden.getPrecioReferencia());
    datos.put("cotizacionEn", orden.getCotizacionEn());
    datos.put("vigencia", orden.getVigencia().name());
    datos.put("estado", orden.getEstado().name());
    outbox.save(fabrica.nuevo(EVENTO_CREADA, "Orden", orden.getId(), datos, ahora));
    return orden;
  }

  private void validarDatosLocales(
      UUID usuarioId,
      String ticker,
      TipoOrden tipoOrden,
      LadoOrden lado,
      int cantidad,
      BigDecimal precioLimite,
      BigDecimal precioStop,
      VigenciaOrden vigencia) {
    Orden.nueva(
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
        ActorOrden.USUARIO,
        usuarioId == null ? null : usuarioId.toString(),
        "Validación local de la orden.",
        reloj.instant());
  }

  @Transactional
  public Orden cambiarEstado(
      UUID ordenId, EstadoOrden nuevo, ActorOrden actor, String actorId, String motivo) {
    return cambiarEstado(
        ordenId, nuevo, actor, actorId, motivo, ContextoTransicionOrden.sinCondicionesEspeciales());
  }

  @Transactional
  public Orden cambiarEstado(
      UUID ordenId,
      EstadoOrden nuevo,
      ActorOrden actor,
      String actorId,
      String motivo,
      ContextoTransicionOrden contexto) {
    return cambiarEstadoInterno(ordenId, nuevo, actor, actorId, motivo, contexto);
  }

  @Transactional
  public Orden cancelarAntesDeAceptacion(
      UUID ordenId, ActorOrden actor, String actorId, String motivo) {
    return cambiarEstadoInterno(
        ordenId,
        EstadoOrden.CANCELADA,
        actor,
        actorId,
        motivo,
        ContextoTransicionOrden.antesDeAceptacionDelBroker());
  }

  @Transactional
  public Orden cancelarRemanente(UUID ordenId, ActorOrden actor, String actorId, String motivo) {
    return cambiarEstadoInterno(
        ordenId,
        EstadoOrden.CANCELADA,
        actor,
        actorId,
        motivo,
        ContextoTransicionOrden.cancelacionDeRemanente());
  }

  private Orden cambiarEstadoInterno(
      UUID ordenId,
      EstadoOrden nuevo,
      ActorOrden actor,
      String actorId,
      String motivo,
      ContextoTransicionOrden contexto) {
    Orden orden = buscar(ordenId);
    EstadoOrden anterior = orden.getEstado();
    Instant ahora = reloj.instant();
    orden.cambiarEstado(nuevo, actor, actorId, motivo, ahora, contexto);
    ordenes.save(orden);

    Map<String, Object> datos = new LinkedHashMap<>();
    datos.put("ordenId", orden.getId().toString());
    datos.put("usuarioId", orden.getUsuarioId().toString());
    datos.put("estadoAnterior", anterior == null ? null : anterior.name());
    datos.put("estadoNuevo", nuevo.name());
    datos.put("actor", actor.name());
    datos.put("actorId", actorId);
    datos.put("motivo", motivo);
    outbox.save(fabrica.nuevo(EVENTO_ESTADO_CAMBIADO, "Orden", orden.getId(), datos, ahora));
    return orden;
  }

  @Transactional(readOnly = true)
  public List<TransicionEstado> historial(UUID ordenId) {
    return buscar(ordenId).getTransiciones();
  }

  private Orden buscar(UUID ordenId) {
    return ordenes.findById(ordenId).orElseThrow(() -> new OrdenNoEncontradaException(ordenId));
  }
}
