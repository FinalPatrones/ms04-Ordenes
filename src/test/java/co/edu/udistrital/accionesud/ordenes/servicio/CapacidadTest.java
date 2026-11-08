package co.edu.udistrital.accionesud.ordenes.servicio;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class CapacidadTest {

    private static final BigDecimal DOS = BigDecimal.valueOf(2);
    private static final BigDecimal MARGEN = new BigDecimal("0.02");

    @Test
    void aMercadoCuentaComisionYMargen() {
        // 200 × 1,02 (comisión) × 1,02 (margen) = 208,08 por acción → 4 con USD 1.000.
        assertThat(PrevisualizacionServicio.maximoComprable(new BigDecimal("200"), DOS, MARGEN,
            new BigDecimal("1000"))).isEqualTo(4);
        assertThat(PrevisualizacionServicio.costoCompra(new BigDecimal("200"), DOS, MARGEN, 4))
            .isEqualByComparingTo("832.32");
    }

    @Test
    void conPrecioLimiteNoHayMargen() {
        assertThat(PrevisualizacionServicio.maximoComprable(new BigDecimal("100"), DOS, BigDecimal.ZERO,
            new BigDecimal("1000"))).isEqualTo(9);
    }

    @Test
    void elRedondeoNoPermitePasarseNiUnCentavo() {
        // Justo en el límite: 1 acción cuesta 102,00; con 101,99 no alcanza.
        assertThat(PrevisualizacionServicio.maximoComprable(new BigDecimal("100"), DOS, BigDecimal.ZERO,
            new BigDecimal("102.00"))).isEqualTo(1);
        assertThat(PrevisualizacionServicio.maximoComprable(new BigDecimal("100"), DOS, BigDecimal.ZERO,
            new BigDecimal("101.99"))).isZero();
    }

    @Test
    void sinSaldoNoSePuedeComprar() {
        assertThat(PrevisualizacionServicio.maximoComprable(new BigDecimal("100"), DOS, MARGEN, BigDecimal.ZERO))
            .isZero();
    }
}
