package co.edu.udistrital.accionesud.ordenes.servicio;

import co.edu.udistrital.accionesud.ordenes.dominio.TipoOrden;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

/**
 * Cuánto puede comprar y vender el usuario de una acción, con el precio de referencia, la
 * comisión vigente y el margen por cambio de precio (solo a mercado, en %).
 */
@Schema(example = "{\"ticker\":\"AAPL\",\"mercadoCodigo\":\"NASDAQ\",\"tipo\":\"MARKET\",\"precio\":228.10,"
    + "\"porcentajeComision\":1.00,\"margenPct\":2,\"saldoDisponible\":1000.00,\"maximoCompra\":4,"
    + "\"montoMaximoCompra\":939.90,\"maximoVenta\":12}")
public record Capacidad(String ticker, String mercadoCodigo, TipoOrden tipo, BigDecimal precio,
        BigDecimal porcentajeComision, BigDecimal margenPct, BigDecimal saldoDisponible, long maximoCompra,
        BigDecimal montoMaximoCompra, long maximoVenta) {
}
