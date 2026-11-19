package co.edu.udistrital.accionesud.ordenes.orden.validacion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import co.edu.udistrital.accionesud.ordenes.dominio.LadoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.RechazoOrdenException;
import co.edu.udistrital.accionesud.ordenes.dominio.TipoOrden;
import co.edu.udistrital.accionesud.ordenes.servicio.Previsualizacion;
import co.edu.udistrital.accionesud.ordenes.servicio.SolicitudOrden;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReglasValidacionOrdenTest {

    private static final Instant APERTURA = Instant.parse("2026-11-19T14:30:00Z");

    @Test
    void mercadoCerradoExigeConfirmacionPeroPermiteLaColaConfirmada() {
        ReglaMercadoAbierto regla = new ReglaMercadoAbierto();
        assertTrue(regla.validar(contexto(true, true, false, LadoOrden.COMPRA)).isEmpty());
        assertTrue(regla.validar(contexto(false, true, true, LadoOrden.COMPRA)).isEmpty());
        MotivoRechazo motivo = regla.validar(contexto(false, true, false, LadoOrden.COMPRA)).orElseThrow();
        assertEquals(RechazoOrdenException.CONFIRMAR_ENCOLADO, motivo.codigo());
        assertEquals("El mercado NASDAQ está cerrado. Confirme para dejar la orden en cola hasta " + APERTURA,
            motivo.mensaje());
    }

    @Test
    void usuarioRestringidoNoPuedeOperar() {
        ReglaUsuarioNoRestringido regla = new ReglaUsuarioNoRestringido();
        assertTrue(regla.validar(ContextoOrden.paraUsuario(true)).isEmpty());
        assertEquals(RechazoOrdenException.SIN_PERMISO,
            regla.validar(ContextoOrden.paraUsuario(false)).orElseThrow().codigo());
    }

    @Test
    void limiteDiarioRespetaLaDecisionDeLaPoliticaExterna() {
        ContextoOrden base = contexto(true, true, false, LadoOrden.COMPRA);
        ReglaLimiteDiario regla = new ReglaLimiteDiario();
        assertTrue(regla.validar(base).isEmpty());
        ContextoOrden excedida = new ContextoOrden(base.solicitud(), base.previsualizacion(),
            true, false, false, false);
        assertEquals(RechazoOrdenException.SIN_PERMISO, regla.validar(excedida).orElseThrow().codigo());
    }

    @Test
    void fondosDistingueComprasYVentasYConservaLosMensajes() {
        ReglaFondosSuficientes regla = new ReglaFondosSuficientes();
        assertTrue(regla.validar(contexto(true, true, false, LadoOrden.COMPRA)).isEmpty());
        assertTrue(regla.validar(contexto(true, true, false, LadoOrden.VENTA)).isEmpty());
        MotivoRechazo compra = regla.validar(contexto(true, false, false, LadoOrden.COMPRA)).orElseThrow();
        assertEquals(RechazoOrdenException.FONDOS_INSUFICIENTES, compra.codigo());
        assertEquals("Saldo disponible insuficiente: USD 10, se necesitan USD 100", compra.mensaje());
        MotivoRechazo venta = regla.validar(contexto(true, false, false, LadoOrden.VENTA)).orElseThrow();
        assertEquals(RechazoOrdenException.ACCIONES_INSUFICIENTES, venta.codigo());
        assertEquals("Acciones disponibles insuficientes: tiene 10", venta.mensaje());
        assertEquals(venta.codigo(), venta.excepcion().getCodigo());
        assertEquals(venta.mensaje(), venta.excepcion().getMessage());
    }

    @Test
    void dobleAutorizacionSoloSeExigeCuandoLaPoliticaLoIndica() {
        ContextoOrden base = contexto(true, true, false, LadoOrden.COMPRA);
        ReglaAutorizacionDoble regla = new ReglaAutorizacionDoble();
        assertTrue(regla.validar(base).isEmpty());
        assertTrue(regla.validar(new ContextoOrden(base.solicitud(), base.previsualizacion(),
            true, true, true, true)).isEmpty());
        assertEquals(RechazoOrdenException.SIN_PERMISO, regla.validar(new ContextoOrden(
            base.solicitud(), base.previsualizacion(), true, true, true, false)).orElseThrow().codigo());
    }

    static ContextoOrden contexto(boolean abierto, boolean suficiente, boolean confirmar, LadoOrden lado) {
        SolicitudOrden solicitud = new SolicitudOrden("AAPL", lado, TipoOrden.MARKET,
            BigDecimal.ONE, null, null, confirmar);
        Previsualizacion vista = new Previsualizacion("AAPL", "Apple", "NASDAQ", lado, TipoOrden.MARKET,
            BigDecimal.ONE, BigDecimal.TEN, null, null, BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.ZERO,
            BigDecimal.TEN, new BigDecimal("100"), suficiente, BigDecimal.TEN, abierto, APERTURA,
            !abierto, List.of());
        return ContextoOrden.paraConfirmacion(solicitud, vista);
    }
}
