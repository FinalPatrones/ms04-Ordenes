package co.edu.udistrital.accionesud.ordenes.servicio;

import co.edu.udistrital.accionesud.ordenes.dominio.LadoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.TipoOrden;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;

/**
 * Orden que el usuario arma en el ticket (UI-INV-04). Admite MARKET, LIMIT, STOP_LOSS y
 * TAKE_PROFIT; las órdenes condicionales son únicamente de venta. {@code confirmarEncolado} es la confirmación
 * explícita para dejarla en cola cuando el mercado está cerrado (CU-02).
 */
@Schema(example = "{\"ticker\":\"AAPL\",\"lado\":\"COMPRA\",\"tipo\":\"LIMIT\",\"cantidad\":10,"
    + "\"precioLimite\":228.50,\"confirmarEncolado\":false}")
public record SolicitudOrden(
        @NotBlank @Pattern(regexp = "^[A-Za-z][A-Za-z0-9.]{0,9}$", message = "ticker inválido") String ticker,
        @NotNull LadoOrden lado,
        @NotNull TipoOrden tipo,
        @NotNull @DecimalMin(value = "1", message = "mínimo 1 acción")
        @DecimalMax(value = "100000", message = "máximo 100000 acciones")
        @Digits(integer = 6, fraction = 0, message = "solo acciones enteras") BigDecimal cantidad,
        @DecimalMin(value = "0.01", message = "debe ser mayor que cero")
        @Digits(integer = 9, fraction = 2, message = "máximo 2 decimales") BigDecimal precioLimite,
        @DecimalMin(value = "0.01", message = "debe ser mayor que cero")
        @Digits(integer = 9, fraction = 2, message = "máximo 2 decimales") BigDecimal precioStop,
        Boolean confirmarEncolado) {

    /** {@code true} solo si el usuario confirmó explícitamente el encolado. */
    public boolean encoladoConfirmado() {
        return Boolean.TRUE.equals(confirmarEncolado);
    }

    public String tickerNormalizado() {
        return ticker.trim().toUpperCase(java.util.Locale.ROOT);
    }
}
