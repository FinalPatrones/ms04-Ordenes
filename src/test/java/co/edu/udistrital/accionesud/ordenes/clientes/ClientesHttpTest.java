package co.edu.udistrital.accionesud.ordenes.clientes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import co.edu.udistrital.accionesud.ordenes.dominio.LadoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.RechazoOrdenException;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

class ClientesHttpTest {

    private final JsonMapper json = JsonMapper.builder().build();
    private final RestClient.Builder constructor = RestClient.builder().baseUrl("http://servicio");
    private final MockRestServiceServer servidor = MockRestServiceServer.bindTo(constructor).build();

    @Test
    void ms02EntregaLaAccionYElEstadoDelMercado() {
        servidor.expect(requestTo("http://servicio/acciones/AAPL")).andRespond(withSuccess(
            "{\"ticker\":\"AAPL\",\"empresa\":\"Apple Inc.\",\"codigoMercado\":\"NASDAQ\",\"habilitada\":true}",
            MediaType.APPLICATION_JSON));
        servidor.expect(requestTo("http://servicio/acciones/ZZZZ")).andRespond(withResourceNotFound());
        servidor.expect(requestTo("http://servicio/mercados/NASDAQ/estado")).andRespond(withSuccess(
            "{\"abierto\":false,\"proximaApertura\":\"2026-11-05T14:30:00Z\"}", MediaType.APPLICATION_JSON));
        servidor.expect(requestTo("http://servicio/mercados/NYSE/estado")).andRespond(withServerError());
        servidor.expect(requestTo("http://servicio/acciones/MSFT")).andRespond(withServerError());
        Mercados ms02 = new ClientesHttp.Ms02(constructor.build(), json);

        assertThat(ms02.accion("AAPL")).hasValueSatisfying(a -> {
            assertThat(a.mercadoCodigo()).isEqualTo("NASDAQ");
            assertThat(a.habilitada()).isTrue();
        });
        assertThat(ms02.accion("ZZZZ")).isEmpty();
        assertThat(ms02.estado("NASDAQ").proximaApertura()).isEqualTo(Instant.parse("2026-11-05T14:30:00Z"));
        assertThatThrownBy(() -> ms02.estado("NYSE")).isInstanceOf(ServicioNoDisponibleException.class);
        assertThatThrownBy(() -> ms02.accion("MSFT")).isInstanceOf(ServicioNoDisponibleException.class);
        servidor.verify();
    }

    @Test
    void ms02EntregaElCalendarioConZonaYFeriados() {
        servidor.expect(requestTo("http://servicio/mercados/NYSE/calendario")).andRespond(withSuccess(
            "{\"codigo\":\"NYSE\",\"zonaHoraria\":\"America/New_York\",\"feriados\":[{\"fecha\":\"2026-11-26\","
                + "\"nombre\":\"Thanksgiving\"},{\"fecha\":\"\"}],\"horariosEspeciales\":[{\"fecha\":\"2026-11-27\"}]}",
            MediaType.APPLICATION_JSON));
        servidor.expect(requestTo("http://servicio/mercados/LSE/calendario")).andRespond(withServerError());
        Mercados ms02 = new ClientesHttp.Ms02(constructor.build(), json);

        var calendario = ms02.calendario("NYSE");
        assertThat(calendario.zona()).isEqualTo(java.time.ZoneId.of("America/New_York"));
        assertThat(calendario.feriados()).containsExactly(java.time.LocalDate.parse("2026-11-26"));
        assertThatThrownBy(() -> ms02.calendario("LSE")).isInstanceOf(ServicioNoDisponibleException.class);
        servidor.verify();
    }

    @Test
    void unaRespuestaQueNoEsJsonEsUnServicioNoDisponible() {
        servidor.expect(requestTo("http://servicio/acciones/AAPL"))
            .andRespond(withSuccess("<!doctype html><title>x</title>", MediaType.TEXT_HTML));
        Mercados ms02 = new ClientesHttp.Ms02(constructor.build(), json);
        assertThatThrownBy(() -> ms02.accion("AAPL"))
            .isInstanceOf(ServicioNoDisponibleException.class)
            .hasMessageContaining("ms02");
    }

    @Test
    void ms03EntregaElUltimoPrecio() {
        servidor.expect(requestTo("http://servicio/cotizaciones/AAPL")).andRespond(withSuccess(
            "{\"ticker\":\"AAPL\",\"ultimoPrecio\":\"227.48\"}", MediaType.APPLICATION_JSON));
        servidor.expect(requestTo("http://servicio/cotizaciones/ZZZZ")).andRespond(withResourceNotFound());
        servidor.expect(requestTo("http://servicio/cotizaciones/MSFT"))
            .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        servidor.expect(requestTo("http://servicio/cotizaciones/KO")).andRespond(r -> {
            throw new IOException("sin red");
        });
        Cotizaciones ms03 = new ClientesHttp.Ms03(constructor.build(), json);

        assertThat(ms03.ultimoPrecio("AAPL")).contains(new BigDecimal("227.48"));
        assertThat(ms03.ultimoPrecio("ZZZZ")).isEmpty();
        assertThatThrownBy(() -> ms03.ultimoPrecio("MSFT")).isInstanceOf(ServicioNoDisponibleException.class);
        assertThatThrownBy(() -> ms03.ultimoPrecio("KO")).isInstanceOf(ServicioNoDisponibleException.class);
    }

    @Test
    void ms06CalculaValidaReservaYLibera() {
        UUID reserva = UUID.randomUUID();
        servidor.expect(requestTo("http://servicio/interno/comisiones/calcular")).andExpect(method(HttpMethod.POST))
            .andRespond(withSuccess("{\"base\":1000.00,\"porcentaje\":2.00,\"total\":20.00}",
                MediaType.APPLICATION_JSON));
        servidor.expect(requestTo("http://servicio/interno/fondos/validar")).andRespond(withSuccess(
            "{\"suficiente\":true,\"disponible\":5000.00,\"requerido\":1020.00}", MediaType.APPLICATION_JSON));
        servidor.expect(requestTo("http://servicio/interno/reservas"))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("\"lado\":\"COMPRA\"")))
            .andRespond(withSuccess("{\"reservaId\":\"" + reserva + "\"}", MediaType.APPLICATION_JSON));
        servidor.expect(requestTo("http://servicio/interno/reservas"))
            .andRespond(withStatus(HttpStatus.CONFLICT).contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body("{\"detail\":\"Saldo insuficiente\",\"codigo\":\"FONDOS_INSUFICIENTES\"}"));
        servidor.expect(requestTo("http://servicio/interno/reservas/" + reserva)).andExpect(method(HttpMethod.DELETE))
            .andRespond(withResourceNotFound());
        servidor.expect(requestTo("http://servicio/interno/reservas/" + reserva)).andRespond(withServerError());
        servidor.expect(requestTo("http://servicio/interno/comisiones/calcular")).andRespond(withServerError());
        Fondos ms06 = new ClientesHttp.Ms06(constructor.build(), json);
        UUID usuario = UUID.randomUUID();

        assertThat(ms06.comision("NASDAQ", new BigDecimal("1000")).total()).isEqualByComparingTo("20");
        assertThat(ms06.validar(usuario, LadoOrden.COMPRA, "AAPL", BigDecimal.TEN, new BigDecimal("1020"))
            .suficiente()).isTrue();
        assertThat(ms06.reservar(UUID.randomUUID(), usuario, LadoOrden.COMPRA, "AAPL", "NASDAQ", BigDecimal.ONE,
            BigDecimal.TEN)).isEqualTo(reserva);
        assertThatThrownBy(() -> ms06.reservar(UUID.randomUUID(), usuario, LadoOrden.COMPRA, "AAPL", "NASDAQ",
            BigDecimal.ONE, BigDecimal.TEN))
            .isInstanceOfSatisfying(RechazoOrdenException.class,
                e -> assertThat(e.getCodigo()).isEqualTo("FONDOS_INSUFICIENTES"));
        ms06.liberar(reserva);
        assertThatThrownBy(() -> ms06.liberar(reserva)).isInstanceOf(ServicioNoDisponibleException.class);
        assertThatThrownBy(() -> ms06.comision("NASDAQ", BigDecimal.ONE))
            .isInstanceOf(ServicioNoDisponibleException.class);
        servidor.verify();
    }
}
