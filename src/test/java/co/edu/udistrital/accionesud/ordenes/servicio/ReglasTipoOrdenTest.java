package co.edu.udistrital.accionesud.ordenes.servicio;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import co.edu.udistrital.accionesud.ordenes.clientes.ServicioNoDisponibleException;
import co.edu.udistrital.accionesud.ordenes.dominio.LadoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.RechazoOrdenException;
import co.edu.udistrital.accionesud.ordenes.dominio.TipoOrden;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class ReglasTipoOrdenTest {

    private static BigDecimal n(String v) {
        return v == null ? null : new BigDecimal(v);
    }

    private static SolicitudOrden solicitud(TipoOrden t, LadoOrden l, String limite, String stop) {
        return new SolicitudOrden("AAPL", l, t, BigDecimal.TEN, n(limite), n(stop), null);
    }

    private static void campos(TipoOrden t, LadoOrden l, String limite, String stop) {
        ReglasTipoOrden.validar(solicitud(t, l, limite, stop));
    }

    @Test
    void condicionalesSoloSeVenden() {
        assertThatThrownBy(() -> campos(TipoOrden.STOP_LOSS, LadoOrden.COMPRA, null, "200"))
            .isInstanceOf(RechazoOrdenException.class);
        assertThatThrownBy(() -> campos(TipoOrden.TAKE_PROFIT, LadoOrden.COMPRA, "250", null))
            .isInstanceOf(RechazoOrdenException.class);
    }

    @Test
    void faltaElPrecioDelTipo() {
        assertThatThrownBy(() -> campos(TipoOrden.STOP_LOSS, LadoOrden.VENTA, null, null))
            .isInstanceOf(RechazoOrdenException.class);
        assertThatThrownBy(() -> campos(TipoOrden.TAKE_PROFIT, LadoOrden.VENTA, null, null))
            .isInstanceOf(RechazoOrdenException.class);
        assertThatThrownBy(() -> campos(TipoOrden.LIMIT, LadoOrden.COMPRA, null, null))
            .isInstanceOf(RechazoOrdenException.class);
    }

    @Test
    void sobranCampos() {
        assertThatThrownBy(() -> campos(TipoOrden.STOP_LOSS, LadoOrden.VENTA, "250", "200"))
            .isInstanceOf(RechazoOrdenException.class);
        assertThatThrownBy(() -> campos(TipoOrden.TAKE_PROFIT, LadoOrden.VENTA, "250", "200"))
            .isInstanceOf(RechazoOrdenException.class);
        assertThatThrownBy(() -> campos(TipoOrden.LIMIT, LadoOrden.COMPRA, "10", "5"))
            .isInstanceOf(RechazoOrdenException.class);
        assertThatThrownBy(() -> campos(TipoOrden.MARKET, LadoOrden.COMPRA, "10", null))
            .isInstanceOf(RechazoOrdenException.class);
        assertThatThrownBy(() -> campos(TipoOrden.MARKET, LadoOrden.COMPRA, null, "5"))
            .isInstanceOf(RechazoOrdenException.class);
    }

    @Test
    void combinacionesValidas() {
        assertThatCode(() -> {
            campos(TipoOrden.MARKET, LadoOrden.COMPRA, null, null);
            campos(TipoOrden.LIMIT, LadoOrden.COMPRA, "228.50", null);
            campos(TipoOrden.STOP_LOSS, LadoOrden.VENTA, null, "200");
            campos(TipoOrden.TAKE_PROFIT, LadoOrden.VENTA, "250", null);
        }).doesNotThrowAnyException();
    }

    @Test
    void coherenciaConElPrecioActual() {
        BigDecimal actual = n("228.10");
        assertThatThrownBy(() -> ReglasTipoOrden.validarPrecioActivacion(
            solicitud(TipoOrden.STOP_LOSS, LadoOrden.VENTA, null, "228.10"), actual))
            .hasMessageContaining("228.10");
        assertThatThrownBy(() -> ReglasTipoOrden.validarPrecioActivacion(
            solicitud(TipoOrden.TAKE_PROFIT, LadoOrden.VENTA, "228.10", null), actual))
            .hasMessageContaining("228.10");
        assertThatCode(() -> {
            ReglasTipoOrden.validarPrecioActivacion(
                solicitud(TipoOrden.STOP_LOSS, LadoOrden.VENTA, null, "220"), actual);
            ReglasTipoOrden.validarPrecioActivacion(
                solicitud(TipoOrden.TAKE_PROFIT, LadoOrden.VENTA, "240", null), actual);
        }).doesNotThrowAnyException();
    }

    @Test
    void sinCotizacionNoSePuedeValidarUnaCondicional() {
        assertThatThrownBy(() -> ReglasTipoOrden.validarPrecioActivacion(
            solicitud(TipoOrden.STOP_LOSS, LadoOrden.VENTA, null, "200"), null))
            .isInstanceOf(ServicioNoDisponibleException.class);
    }
}
