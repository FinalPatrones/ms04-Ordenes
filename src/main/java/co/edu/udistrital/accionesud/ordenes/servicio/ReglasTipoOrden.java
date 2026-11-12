package co.edu.udistrital.accionesud.ordenes.servicio;

import co.edu.udistrital.accionesud.ordenes.clientes.ServicioNoDisponibleException;
import co.edu.udistrital.accionesud.ordenes.dominio.LadoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.RechazoOrdenException;
import co.edu.udistrital.accionesud.ordenes.dominio.TipoOrden;
import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.Set;

/**
 * Datos que exige cada tipo de orden: MARKET y LIMIT, y las condicionales Stop Loss y
 * Take Profit, que solo son de venta y se activan con un precio respecto al actual.
 */
final class ReglasTipoOrden {

    private static final Set<TipoOrden> SOPORTADOS =
        EnumSet.of(TipoOrden.MARKET, TipoOrden.LIMIT, TipoOrden.STOP_LOSS, TipoOrden.TAKE_PROFIT);
    private static final Set<TipoOrden> CON_PRECIO_LIMITE = EnumSet.of(TipoOrden.LIMIT, TipoOrden.TAKE_PROFIT);
    private static final Set<TipoOrden> CONDICIONALES = EnumSet.of(TipoOrden.STOP_LOSS, TipoOrden.TAKE_PROFIT);

    private ReglasTipoOrden() {
    }

    static boolean usaPrecioLimite(TipoOrden tipo) {
        return CON_PRECIO_LIMITE.contains(tipo);
    }

    /** Tipo y precio límite del letrero de capacidad. */
    static void validarTipo(TipoOrden tipo, BigDecimal precioLimite) {
        exigirSoportado(tipo);
        exigir(!usaPrecioLimite(tipo) || positivo(precioLimite), "Una orden " + tipo + " necesita el precio límite");
    }

    /** Coherencia de la solicitud: cada precio solo en el tipo que lo usa. */
    static void validar(SolicitudOrden s) {
        TipoOrden tipo = s.tipo();
        exigirSoportado(tipo);
        exigir(!usaPrecioLimite(tipo) || s.precioLimite() != null, "Una orden " + tipo + " necesita el precio límite");
        exigir(!CONDICIONALES.contains(tipo) || s.lado() == LadoOrden.VENTA,
            "Las órdenes condicionales solo pueden ser de venta");
        exigir(tipo != TipoOrden.STOP_LOSS || positivo(s.precioStop()),
            "El Stop Loss necesita el precio de activación (precioStop)");
        exigir(tipo == TipoOrden.STOP_LOSS || s.precioStop() == null,
            "El precio de activación solo aplica a órdenes condicionales");
        exigir(usaPrecioLimite(tipo) || s.precioLimite() == null, "El precio límite solo aplica a órdenes LIMIT");
    }

    /** El Stop Loss va por debajo del precio actual y el Take Profit por encima. */
    static void validarPrecioActivacion(SolicitudOrden s, BigDecimal referencia) {
        if (!CONDICIONALES.contains(s.tipo())) {
            return;
        }
        if (referencia == null) {
            throw new ServicioNoDisponibleException("No hay cotización para validar el precio de activación", null);
        }
        exigir(s.tipo() != TipoOrden.STOP_LOSS || s.precioStop().compareTo(referencia) < 0,
            "El Stop Loss debe quedar por debajo del precio actual (USD " + referencia + ").");
        exigir(s.tipo() != TipoOrden.TAKE_PROFIT || s.precioLimite().compareTo(referencia) > 0,
            "El Take Profit debe quedar por encima del precio actual (USD " + referencia + ").");
    }

    private static void exigirSoportado(TipoOrden tipo) {
        exigir(SOPORTADOS.contains(tipo), "Tipo de orden no soportado");
    }

    private static boolean positivo(BigDecimal valor) {
        return valor != null && valor.signum() > 0;
    }

    private static void exigir(boolean condicion, String mensaje) {
        if (!condicion) {
            throw new RechazoOrdenException(RechazoOrdenException.DATOS_INVALIDOS, mensaje);
        }
    }
}
