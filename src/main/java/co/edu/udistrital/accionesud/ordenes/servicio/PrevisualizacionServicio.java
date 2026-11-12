package co.edu.udistrital.accionesud.ordenes.servicio;

import co.edu.udistrital.accionesud.ordenes.clientes.Cotizaciones;
import co.edu.udistrital.accionesud.ordenes.clientes.Fondos;
import co.edu.udistrital.accionesud.ordenes.clientes.Fondos.Comision;
import co.edu.udistrital.accionesud.ordenes.clientes.Fondos.Validacion;
import co.edu.udistrital.accionesud.ordenes.clientes.Mercados;
import co.edu.udistrital.accionesud.ordenes.clientes.Mercados.Accion;
import co.edu.udistrital.accionesud.ordenes.clientes.Mercados.EstadoMercado;
import co.edu.udistrital.accionesud.ordenes.clientes.ServicioNoDisponibleException;
import co.edu.udistrital.accionesud.ordenes.dominio.LadoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.Orden;
import co.edu.udistrital.accionesud.ordenes.dominio.RechazoOrdenException;
import co.edu.udistrital.accionesud.ordenes.dominio.TipoOrden;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Calcula la previsualización con ms02 (acción y horario), ms03 (precio) y ms06 (comisión
 * y saldo). No guarda nada. La misma cuenta da el monto que la saga reserva.
 */
@Service
public class PrevisualizacionServicio {

    private final Mercados mercados;
    private final Cotizaciones cotizaciones;
    private final Fondos fondos;
    private final BigDecimal margenMercado;
    private final int diasHabiles;

    public PrevisualizacionServicio(Mercados mercados, Cotizaciones cotizaciones, Fondos fondos,
            @Value("${ms04.margen-mercado:0.02}") BigDecimal margenMercado,
            @Value("${ms04.vencimiento.dias-habiles:2}") int diasHabiles) {
        this.mercados = mercados;
        this.cotizaciones = cotizaciones;
        this.fondos = fondos;
        this.margenMercado = margenMercado;
        this.diasHabiles = diasHabiles;
    }

    /**
     * Cuánto puede comprar y vender el usuario de una acción (letrero de Operar): acciones
     * enteras que alcanzan con el saldo disponible pagando la comisión vigente y, a mercado,
     * el margen por el cambio de precio entre la previsualización y la ejecución; y las
     * acciones libres para vender (las apartadas en otras órdenes no cuentan).
     */
    public Capacidad capacidad(UUID usuarioId, String tickerPedido, TipoOrden tipo, BigDecimal precioLimite) {
        validarTipo(tipo, precioLimite);
        String ticker = tickerPedido.trim().toUpperCase(Locale.ROOT);
        Accion accion = mercados.accion(ticker).filter(Accion::habilitada).orElseThrow(() ->
            new RechazoOrdenException(RechazoOrdenException.ACCION_NO_DISPONIBLE,
                "La acción " + ticker + " no está disponible para operar"));
        BigDecimal precio = tipo == TipoOrden.LIMIT ? precioLimite : precioDeReferencia(ticker);
        BigDecimal porcentaje = fondos.comision(accion.mercadoCodigo(), precio).porcentaje();
        BigDecimal margen = tipo == TipoOrden.MARKET ? margenMercado : BigDecimal.ZERO;
        BigDecimal saldo = fondos.validar(usuarioId, LadoOrden.COMPRA, ticker, BigDecimal.ONE, BigDecimal.ZERO)
            .disponible();
        BigDecimal libres = fondos.validar(usuarioId, LadoOrden.VENTA, ticker, BigDecimal.ONE, null).disponible();

        long maximo = maximoComprable(precio, porcentaje, margen, saldo);
        BigDecimal montoMaximo = maximo == 0 ? BigDecimal.ZERO.setScale(2)
            : costoCompra(precio, porcentaje, margen, maximo);
        return new Capacidad(ticker, accion.mercadoCodigo(), tipo, precio, porcentaje,
            margen.movePointRight(2).stripTrailingZeros(), dinero(saldo), maximo, montoMaximo,
            libres.setScale(0, RoundingMode.DOWN).longValue());
    }

    private static void validarTipo(TipoOrden tipo, BigDecimal precioLimite) {
        if (tipo != TipoOrden.MARKET && tipo != TipoOrden.LIMIT
                && tipo != TipoOrden.STOP_LOSS && tipo != TipoOrden.TAKE_PROFIT) {
            throw new RechazoOrdenException(RechazoOrdenException.DATOS_INVALIDOS,
                "Tipo de orden no soportado");
        }
        if ((tipo == TipoOrden.LIMIT || tipo == TipoOrden.TAKE_PROFIT)
                && (precioLimite == null || precioLimite.signum() <= 0)) {
            throw new RechazoOrdenException(RechazoOrdenException.DATOS_INVALIDOS,
                "Una orden " + tipo + " necesita el precio límite");
        }
    }

    private BigDecimal precioDeReferencia(String ticker) {
        return cotizaciones.ultimoPrecio(ticker).orElseThrow(() ->
            new ServicioNoDisponibleException("No hay cotización de " + ticker + " para estimar la orden", null));
    }

    /** Acciones enteras cuyo costo (valor + comisión, más el margen a mercado) cabe en el saldo. */
    static long maximoComprable(BigDecimal precio, BigDecimal porcentaje, BigDecimal margen, BigDecimal saldo) {
        if (saldo.signum() <= 0 || precio.signum() <= 0) {
            return 0;
        }
        BigDecimal factor = BigDecimal.ONE.add(porcentaje.movePointLeft(2)).multiply(BigDecimal.ONE.add(margen));
        long n = saldo.divide(precio.multiply(factor), 0, RoundingMode.DOWN).longValue();
        // El redondeo de la comisión y del margen puede pasarse por un centavo: se ajusta.
        while (n > 0 && costoCompra(precio, porcentaje, margen, n).compareTo(saldo) > 0) {
            n--;
        }
        return n;
    }

    /** Lo que se reserva al comprar {@code n} acciones: misma cuenta que la saga. */
    static BigDecimal costoCompra(BigDecimal precio, BigDecimal porcentaje, BigDecimal margen, long n) {
        BigDecimal valor = dinero(precio.multiply(BigDecimal.valueOf(n)));
        BigDecimal comision = dinero(valor.multiply(porcentaje).movePointLeft(2));
        return dinero(valor.add(comision).multiply(BigDecimal.ONE.add(margen)));
    }

    public Previsualizacion calcular(UUID usuarioId, SolicitudOrden s) {
        validar(s);
        String ticker = s.tickerNormalizado();
        Accion accion = mercados.accion(ticker).filter(Accion::habilitada).orElseThrow(() ->
            new RechazoOrdenException(RechazoOrdenException.ACCION_NO_DISPONIBLE,
                "La acción " + ticker + " no está disponible para operar"));
        EstadoMercado estado = mercados.estado(accion.mercadoCodigo());
        BigDecimal referencia = cotizaciones.ultimoPrecio(ticker).orElse(null);
        BigDecimal precio = s.tipo() == TipoOrden.LIMIT || s.tipo() == TipoOrden.TAKE_PROFIT
            ? s.precioLimite() : s.tipo() == TipoOrden.STOP_LOSS ? s.precioStop() : referencia;
        if (precio == null) {
            throw new ServicioNoDisponibleException("No hay cotización de " + ticker + " para estimar la orden", null);
        }
        validarPrecioActivacion(s, referencia);

        BigDecimal valor = dinero(precio.multiply(s.cantidad()));
        Comision comision = fondos.comision(accion.mercadoCodigo(), valor);
        boolean compra = s.lado() == LadoOrden.COMPRA;
        BigDecimal total = compra ? valor.add(comision.total()) : valor.subtract(comision.total());
        BigDecimal reserva = compra ? montoReserva(s.tipo(), total) : null;
        Validacion validacion = fondos.validar(usuarioId, s.lado(), ticker, s.cantidad(), reserva);

        return new Previsualizacion(ticker, accion.empresa(), accion.mercadoCodigo(), s.lado(), s.tipo(),
            s.cantidad(), referencia, s.precioLimite(), s.precioStop(), valor,
            comision.porcentaje(), comision.total(), total,
            reserva, validacion.suficiente(), validacion.disponible(), estado.abierto(), estado.proximaApertura(),
            !estado.abierto(), avisos(s, accion, estado, validacion));
    }

    private List<String> avisos(SolicitudOrden s, Accion accion, EstadoMercado estado, Validacion validacion) {
        boolean compra = s.lado() == LadoOrden.COMPRA;
        List<String> avisos = new ArrayList<>();
        if (s.tipo() == TipoOrden.MARKET) {
            avisos.add("A mercado el precio final puede variar." + (compra
                ? " Se reserva un " + margenMercado.movePointRight(2).stripTrailingZeros().toPlainString()
                    + " % adicional que se devuelve al ejecutarse." : ""));
        }
        if (s.tipo() == TipoOrden.STOP_LOSS) {
            avisos.add("Stop Loss: el broker la activa cuando el precio baje hasta USD "
                + s.precioStop().toPlainString() + " y vende a mercado; el precio final puede ser menor.");
        }
        if (s.tipo() == TipoOrden.TAKE_PROFIT) {
            avisos.add("Take Profit: el broker la ejecuta cuando el precio llegue a USD "
                + s.precioLimite().toPlainString() + " o más.");
        }

        if (!estado.abierto()) {
            avisos.add("El mercado " + accion.mercadoCodigo() + " está cerrado: si la confirma, la orden queda en "
                + "cola hasta la próxima apertura con " + (compra ? "el saldo" : "las acciones")
                + " apartado" + (compra ? "" : "s") + ". Si no se envía en " + diasHabiles
                + " días hábiles, vence a medianoche y se devuelve lo apartado.");
        }
        if (!validacion.suficiente()) {
            avisos.add(compra ? "Saldo disponible insuficiente." : "No tiene suficientes acciones disponibles.");
        }
        return avisos;
    }

    /** Monto que se reserva en una compra: el total, más el margen si es a mercado. */
    BigDecimal montoReserva(TipoOrden tipo, BigDecimal total) {
        return tipo == TipoOrden.MARKET ? dinero(total.multiply(BigDecimal.ONE.add(margenMercado))) : total;
    }

    /**
     * Lo que la saga reserva para una orden ya creada. Una compra a mercado se recalcula con
     * el precio de ahora (pudo esperar en cola toda la noche).
     */
    public BigDecimal montoReserva(Orden orden) {
        if (orden.getLado() == LadoOrden.VENTA) {
            return null;
        }
        if (orden.getTipo() != TipoOrden.MARKET) {
            return orden.getMontoEstimado();
        }
        BigDecimal precio = cotizaciones.ultimoPrecio(orden.getTicker()).orElseThrow(() ->
            new ServicioNoDisponibleException("No hay cotización de " + orden.getTicker(), null));
        BigDecimal valor = dinero(precio.multiply(orden.getCantidad()));
        return montoReserva(TipoOrden.MARKET, valor.add(fondos.comision(orden.getMercadoCodigo(), valor).total()));
    }

    private static void validar(SolicitudOrden s) {
        if (s.tipo() != TipoOrden.MARKET && s.tipo() != TipoOrden.LIMIT
                && s.tipo() != TipoOrden.STOP_LOSS && s.tipo() != TipoOrden.TAKE_PROFIT) {
            throw new RechazoOrdenException(RechazoOrdenException.DATOS_INVALIDOS,
                "Tipo de orden no soportado");
        }
        if (s.tipo() == TipoOrden.LIMIT && s.precioLimite() == null) {
            throw new RechazoOrdenException(RechazoOrdenException.DATOS_INVALIDOS,
                "Una orden LIMIT necesita el precio límite");
        }
        if (s.tipo() == TipoOrden.TAKE_PROFIT && s.precioLimite() == null) {
            throw new RechazoOrdenException(RechazoOrdenException.DATOS_INVALIDOS,
                "Una orden TAKE_PROFIT necesita el precio límite");
        }
        boolean condicional = s.tipo() == TipoOrden.STOP_LOSS || s.tipo() == TipoOrden.TAKE_PROFIT;
        if (condicional && s.lado() != LadoOrden.VENTA) {
            throw new RechazoOrdenException(RechazoOrdenException.DATOS_INVALIDOS,
                "Las órdenes condicionales solo pueden ser de venta");
        }
        if (s.tipo() == TipoOrden.STOP_LOSS
                && (s.precioStop() == null || s.precioStop().signum() <= 0)) {
            throw new RechazoOrdenException(RechazoOrdenException.DATOS_INVALIDOS,
                "El Stop Loss necesita el precio de activación (precioStop)");
        }
        if (s.tipo() != TipoOrden.STOP_LOSS && s.precioStop() != null) {
            throw new RechazoOrdenException(RechazoOrdenException.DATOS_INVALIDOS,
                "El precio de activación solo aplica a órdenes condicionales");
        }
        if (s.tipo() != TipoOrden.LIMIT && s.tipo() != TipoOrden.TAKE_PROFIT && s.precioLimite() != null) {
            throw new RechazoOrdenException(RechazoOrdenException.DATOS_INVALIDOS,
                "El precio límite solo aplica a órdenes LIMIT");
        }
    }

    private static void validarPrecioActivacion(SolicitudOrden s, BigDecimal referencia) {
        if (s.tipo() != TipoOrden.STOP_LOSS && s.tipo() != TipoOrden.TAKE_PROFIT) {
            return;
        }
        if (referencia == null) {
            throw new ServicioNoDisponibleException(
                "No hay cotización para validar el precio de activación", null);
        }
        if (s.tipo() == TipoOrden.STOP_LOSS && s.precioStop().compareTo(referencia) >= 0) {
            throw new RechazoOrdenException(RechazoOrdenException.DATOS_INVALIDOS,
                "El Stop Loss debe quedar por debajo del precio actual (USD " + referencia + ").");
        }
        if (s.tipo() == TipoOrden.TAKE_PROFIT && s.precioLimite().compareTo(referencia) <= 0) {
            throw new RechazoOrdenException(RechazoOrdenException.DATOS_INVALIDOS,
                "El Take Profit debe quedar por encima del precio actual (USD " + referencia + ").");
        }
    }

    static BigDecimal dinero(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_UP);
    }
}
