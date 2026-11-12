package co.edu.udistrital.accionesud.ordenes.servicio;

import co.edu.udistrital.accionesud.ordenes.dominio.LadoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.TipoOrden;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Lo que el usuario ve antes de confirmar (S4-05 · HU-28 · RF-08): valor, comisión de
 * Acciones UD, total, lo que se reservará y si le alcanza. Para una orden a mercado el
 * precio es una referencia; se reserva un margen que se devuelve al ejecutarse.
 */
public record Previsualizacion(String ticker, String empresa, String mercadoCodigo, LadoOrden lado,
        TipoOrden tipo, BigDecimal cantidad, BigDecimal precioReferencia, BigDecimal precioLimite,
        BigDecimal precioStop, BigDecimal valorEstimado, BigDecimal porcentajeComision,
        BigDecimal comision, BigDecimal totalEstimado,
        BigDecimal montoAReservar, boolean suficiente, BigDecimal disponible, boolean mercadoAbierto,
        Instant proximaApertura, boolean requiereConfirmarEncolado, List<String> avisos) {
}
