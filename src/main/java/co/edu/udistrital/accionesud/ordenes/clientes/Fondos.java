package co.edu.udistrital.accionesud.ordenes.clientes;

import co.edu.udistrital.accionesud.ordenes.dominio.LadoOrden;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * Endpoints internos de ms06 que usa la saga (S4-05, S4-06). Un rechazo de negocio (409)
 * llega como {@link co.edu.udistrital.accionesud.ordenes.dominio.RechazoOrdenException};
 * una falla técnica como {@link ServicioNoDisponibleException}.
 */
public interface Fondos {

    Comision comision(String mercadoCodigo, BigDecimal base);

    Validacion validar(UUID usuarioId, LadoOrden lado, String ticker, BigDecimal cantidad, BigDecimal monto);

    UUID reservar(UUID ordenId, UUID usuarioId, LadoOrden lado, String ticker, String mercadoCodigo,
            BigDecimal cantidad, BigDecimal monto);

    void liberar(UUID reservaId);

    /** Comisión calculada por ms06 (parámetros vigentes). */
    record Comision(BigDecimal base, BigDecimal porcentaje, BigDecimal total) {
    }

    /** Fondos (compra) o acciones (venta) suficientes. */
    record Validacion(boolean suficiente, BigDecimal disponible, BigDecimal requerido) {
    }
}
