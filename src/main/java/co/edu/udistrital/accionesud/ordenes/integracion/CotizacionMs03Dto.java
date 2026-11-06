package co.edu.udistrital.accionesud.ordenes.integracion;

import java.math.BigDecimal;
import java.time.Instant;

public record CotizacionMs03Dto(
    String ticker,
    BigDecimal ultimoPrecio,
    Instant precioEn,
    Instant obtenidoEn,
    boolean desactualizado) {}
