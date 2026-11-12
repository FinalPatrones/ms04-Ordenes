package co.edu.udistrital.accionesud.ordenes.dominio;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Lo que el usuario confirmó: la orden y la foto de la previsualización
 * ({@code montoEstimado}, {@code comisionEstimada}).
 */
public record DatosOrden(UUID usuarioId, String ticker, String mercadoCodigo, LadoOrden lado, TipoOrden tipo,
        Vigencia vigencia, BigDecimal cantidad, BigDecimal precioLimite, BigDecimal precioStop,
        BigDecimal montoEstimado,
        BigDecimal comisionEstimada, String claveIdempotencia) {
}
