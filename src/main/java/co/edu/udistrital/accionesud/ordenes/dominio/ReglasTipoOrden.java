package co.edu.udistrital.accionesud.ordenes.dominio;

import java.math.BigDecimal;

/**
 * Reglas de cada tipo de orden (CU-02, CU-10, CU-11 · RF-23 · DT-04), sin dependencias de
 * Spring ni de la base de datos.
 *
 * <ul>
 *   <li>MARKET: sin precios.</li>
 *   <li>LIMIT: {@code precioLimite}.</li>
 *   <li>STOP_LOSS: solo venta, con {@code precioStop} por debajo del precio actual.</li>
 *   <li>TAKE_PROFIT: solo venta, con {@code precioLimite} por encima del precio actual.</li>
 * </ul>
 * En los dos condicionales la ejecuta el broker, no este servicio (DT-04).
 */
public final class ReglasTipoOrden {

    private ReglasTipoOrden() {
    }

    /** {@code true} para los tipos que el broker dispara al llegar el precio. */
    public static boolean esCondicional(TipoOrden tipo) {
        return tipo == TipoOrden.STOP_LOSS || tipo == TipoOrden.TAKE_PROFIT;
    }

    /** Lado permitido y campos obligatorios o prohibidos del tipo. No mira el mercado. */
    public static void validarCampos(TipoOrden tipo, LadoOrden lado, BigDecimal precioLimite,
            BigDecimal precioStop) {
        validarLado(tipo, lado);
        validarPrecioLimite(tipo, precioLimite);
        validarPrecioStop(tipo, precioStop);
    }

    /**
     * Coherencia con el precio actual: el Stop Loss queda por debajo y el Take Profit por
     * encima; de lo contrario se activarían de inmediato.
     */
    public static void validarCoherencia(TipoOrden tipo, BigDecimal precioLimite, BigDecimal precioStop,
            BigDecimal precioActual) {
        if (tipo == TipoOrden.STOP_LOSS && precioStop.compareTo(precioActual) >= 0) {
            throw invalida("El Stop Loss debe quedar por debajo del precio actual (USD "
                + precioActual.toPlainString() + "); el precio stop es USD " + precioStop.toPlainString());
        }
        if (tipo == TipoOrden.TAKE_PROFIT && precioLimite.compareTo(precioActual) <= 0) {
            throw invalida("El Take Profit debe quedar por encima del precio actual (USD "
                + precioActual.toPlainString() + "); el precio objetivo es USD " + precioLimite.toPlainString());
        }
    }

    /** Precio con el que se estima el valor de la orden: el del nivel, o la referencia a mercado. */
    public static BigDecimal precioDeOrden(TipoOrden tipo, BigDecimal precioLimite, BigDecimal precioStop,
            BigDecimal referencia) {
        return switch (tipo) {
            case LIMIT, TAKE_PROFIT -> precioLimite;
            case STOP_LOSS -> precioStop;
            case MARKET -> referencia;
        };
    }

    private static void validarLado(TipoOrden tipo, LadoOrden lado) {
        if (esCondicional(tipo) && lado != LadoOrden.VENTA) {
            throw invalida("Una orden " + tipo + " solo puede ser de venta sobre una posición existente");
        }
    }

    private static void validarPrecioLimite(TipoOrden tipo, BigDecimal precioLimite) {
        switch (tipo) {
            case LIMIT, TAKE_PROFIT -> {
                if (!positivo(precioLimite)) {
                    throw invalida("Una orden " + tipo + " necesita el precio límite");
                }
            }
            default -> {
                if (precioLimite != null) {
                    throw invalida("Una orden " + tipo + " no lleva precio límite");
                }
            }
        }
    }

    private static void validarPrecioStop(TipoOrden tipo, BigDecimal precioStop) {
        if (tipo == TipoOrden.STOP_LOSS && !positivo(precioStop)) {
            throw invalida("Una orden STOP_LOSS necesita el precio stop");
        }
        if (tipo != TipoOrden.STOP_LOSS && precioStop != null) {
            throw invalida("El precio stop solo aplica a órdenes STOP_LOSS");
        }
    }

    private static boolean positivo(BigDecimal valor) {
        return valor != null && valor.signum() > 0;
    }

    private static RechazoOrdenException invalida(String mensaje) {
        return new RechazoOrdenException(RechazoOrdenException.DATOS_INVALIDOS, mensaje);
    }
}
