package co.edu.udistrital.accionesud.ordenes.web;

import co.edu.udistrital.accionesud.ordenes.dominio.LadoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.TipoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.VigenciaOrden;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

public record CrearOrdenRequest(
    @NotBlank String ticker,
    @NotNull TipoOrden tipoOrden,
    @NotNull LadoOrden lado,
    @Positive Integer cantidad,
    @DecimalMin(value = "0.01") BigDecimal precioLimite,
    @DecimalMin(value = "0.01") BigDecimal precioStop,
    @NotNull VigenciaOrden vigencia,
    @NotNull Boolean confirmarEncolado) {}
