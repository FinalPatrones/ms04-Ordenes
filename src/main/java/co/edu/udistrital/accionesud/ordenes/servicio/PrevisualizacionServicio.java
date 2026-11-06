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

    public PrevisualizacionServicio(Mercados mercados, Cotizaciones cotizaciones, Fondos fondos,
            @Value("${ms04.margen-mercado:0.05}") BigDecimal margenMercado) {
        this.mercados = mercados;
        this.cotizaciones = cotizaciones;
        this.fondos = fondos;
        this.margenMercado = margenMercado;
    }

    public Previsualizacion calcular(UUID usuarioId, SolicitudOrden s) {
        validar(s);
        String ticker = s.tickerNormalizado();
        Accion accion = mercados.accion(ticker).filter(Accion::habilitada).orElseThrow(() ->
            new RechazoOrdenException(RechazoOrdenException.ACCION_NO_DISPONIBLE,
                "La acción " + ticker + " no está disponible para operar"));
        EstadoMercado estado = mercados.estado(accion.mercadoCodigo());
        BigDecimal referencia = cotizaciones.ultimoPrecio(ticker).orElse(null);
        BigDecimal precio = s.tipo() == TipoOrden.LIMIT ? s.precioLimite() : referencia;
        if (precio == null) {
            throw new ServicioNoDisponibleException("No hay cotización de " + ticker + " para estimar la orden", null);
        }

        BigDecimal valor = dinero(precio.multiply(s.cantidad()));
        Comision comision = fondos.comision(accion.mercadoCodigo(), valor);
        boolean compra = s.lado() == LadoOrden.COMPRA;
        BigDecimal total = compra ? valor.add(comision.total()) : valor.subtract(comision.total());
        BigDecimal reserva = compra ? montoReserva(s.tipo(), total) : null;
        Validacion validacion = fondos.validar(usuarioId, s.lado(), ticker, s.cantidad(), reserva);

        return new Previsualizacion(ticker, accion.empresa(), accion.mercadoCodigo(), s.lado(), s.tipo(),
            s.cantidad(), referencia, s.precioLimite(), valor, comision.porcentaje(), comision.total(), total,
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
        if (!estado.abierto()) {
            avisos.add("El mercado " + accion.mercadoCodigo() + " está cerrado: la orden quedará en cola hasta "
                + "la próxima apertura si la confirma.");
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
        if (s.tipo() != TipoOrden.MARKET && s.tipo() != TipoOrden.LIMIT) {
            throw new RechazoOrdenException(RechazoOrdenException.DATOS_INVALIDOS,
                "Por ahora solo se operan órdenes MARKET y LIMIT");
        }
        if (s.tipo() == TipoOrden.LIMIT && s.precioLimite() == null) {
            throw new RechazoOrdenException(RechazoOrdenException.DATOS_INVALIDOS,
                "Una orden LIMIT necesita el precio límite");
        }
    }

    static BigDecimal dinero(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_UP);
    }
}
