package co.edu.udistrital.accionesud.ordenes.clientes;

import java.math.BigDecimal;
import java.util.Optional;

/** Último precio de ms03 para estimar las órdenes a mercado. */
@FunctionalInterface
public interface Cotizaciones {

    Optional<BigDecimal> ultimoPrecio(String ticker);
}
