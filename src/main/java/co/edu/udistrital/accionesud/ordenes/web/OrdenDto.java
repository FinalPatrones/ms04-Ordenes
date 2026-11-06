package co.edu.udistrital.accionesud.ordenes.web;

import co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.Orden;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record OrdenDto(
    UUID id,
    UUID usuarioId,
    String ticker,
    String tipoOrden,
    String lado,
    int cantidad,
    BigDecimal precioLimite,
    BigDecimal precioStop,
    BigDecimal precioReferencia,
    Instant cotizacionEn,
    String vigencia,
    EstadoOrden estado,
    Instant creadaEn,
    Instant actualizadaEn,
    Long version) {

  public static OrdenDto desde(Orden orden) {
    return new OrdenDto(
        orden.getId(),
        orden.getUsuarioId(),
        orden.getTicker(),
        orden.getTipoOrden().name(),
        orden.getLado().name(),
        orden.getCantidad(),
        orden.getPrecioLimite(),
        orden.getPrecioStop(),
        orden.getPrecioReferencia(),
        orden.getCotizacionEn(),
        orden.getVigencia().name(),
        orden.getEstado(),
        orden.getCreadaEn(),
        orden.getActualizadaEn(),
        orden.getVersion());
  }
}
