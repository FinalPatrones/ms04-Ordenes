package co.edu.udistrital.accionesud.ordenes.servicio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import co.edu.udistrital.accionesud.ordenes.clientes.Cotizaciones;
import co.edu.udistrital.accionesud.ordenes.clientes.Fondos;
import co.edu.udistrital.accionesud.ordenes.clientes.Mercados;
import co.edu.udistrital.accionesud.ordenes.clientes.Mercados.Accion;
import co.edu.udistrital.accionesud.ordenes.clientes.Mercados.EstadoMercado;
import co.edu.udistrital.accionesud.ordenes.dominio.RechazoOrdenException;
import co.edu.udistrital.accionesud.ordenes.dominio.TipoOrden;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PrevisualizacionTiposTest {
    private static final UUID USUARIO = UUID.randomUUID();

    @Mock private Mercados mercados;
    @Mock private Cotizaciones cotizaciones;
    @Mock private Fondos fondos;
    private PrevisualizacionServicio servicio;

    @BeforeEach
    void preparar() {
        servicio = new PrevisualizacionServicio(mercados, cotizaciones, fondos,
            new BigDecimal("0.02"), 2);
        when(mercados.accion(anyString())).thenReturn(Optional.of(
            new Accion("AAPL", "Apple", "NASDAQ", true)));
        when(mercados.estado("NASDAQ")).thenReturn(new EstadoMercado(true, null));
        when(cotizaciones.ultimoPrecio("AAPL")).thenReturn(Optional.of(new BigDecimal("228.10")));
        when(fondos.comision(anyString(), any())).thenAnswer(i -> {
            BigDecimal base = i.getArgument(1);
            return new Fondos.Comision(base, new BigDecimal("2"), base.multiply(new BigDecimal("0.02")));
        });
        when(fondos.validar(any(), any(), anyString(), any(), any()))
            .thenReturn(new Fondos.Validacion(true, new BigDecimal("10000"), BigDecimal.ZERO));
    }

    private SolicitudOrden solicitud(TipoOrden tipo, String limite, String stop, String lado) {
        return new SolicitudOrden("AAPL", co.edu.udistrital.accionesud.ordenes.dominio.LadoOrden.valueOf(lado),
            tipo, BigDecimal.ONE, limite == null ? null : new BigDecimal(limite),
            stop == null ? null : new BigDecimal(stop), false);
    }

    @Test
    void rechazaCondicionalDeCompra() {
        assertThatThrownBy(() -> servicio.calcular(USUARIO, solicitud(TipoOrden.STOP_LOSS, null, "220", "COMPRA")))
            .isInstanceOf(RechazoOrdenException.class);
        assertThatThrownBy(() -> servicio.calcular(USUARIO, solicitud(TipoOrden.TAKE_PROFIT, "240", null, "COMPRA")))
            .isInstanceOf(RechazoOrdenException.class);
    }

    @Test
    void rechazaCombinacionesDePreciosInvalidas() {
        assertThatThrownBy(() -> servicio.calcular(USUARIO, solicitud(TipoOrden.STOP_LOSS, "220", "220", "VENTA")))
            .isInstanceOf(RechazoOrdenException.class);
        assertThatThrownBy(() -> servicio.calcular(USUARIO, solicitud(TipoOrden.TAKE_PROFIT, null, "240", "VENTA")))
            .isInstanceOf(RechazoOrdenException.class);
    }

    @Test
    void rechazaActivadoresEnElLadoIncorrectoDelPrecio() {
        assertThatThrownBy(() -> servicio.calcular(USUARIO, solicitud(TipoOrden.STOP_LOSS, null, "228.10", "VENTA")))
            .hasMessageContaining("228.10");
        assertThatThrownBy(() -> servicio.calcular(USUARIO, solicitud(TipoOrden.TAKE_PROFIT, "228.10", null, "VENTA")))
            .hasMessageContaining("228.10");
    }

    @Test
    void aceptaStopLossYTakeProfit() {
        assertThat(servicio.calcular(USUARIO, solicitud(TipoOrden.STOP_LOSS, null, "220", "VENTA"))
            .avisos()).anyMatch(a -> a.contains("Stop Loss"));
        assertThat(servicio.calcular(USUARIO, solicitud(TipoOrden.TAKE_PROFIT, "240", null, "VENTA"))
            .avisos()).anyMatch(a -> a.contains("Take Profit"));
    }

    @Test
    void limitConservaPrecioReferencia() {
        Previsualizacion p = servicio.calcular(USUARIO, solicitud(TipoOrden.LIMIT, "210", null, "VENTA"));
        assertThat(p.precioReferencia()).isEqualByComparingTo("228.10");
    }
}
