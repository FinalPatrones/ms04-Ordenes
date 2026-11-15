package co.edu.udistrital.accionesud.ordenes.servicio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import co.edu.udistrital.accionesud.ordenes.PruebaConPostgres;
import co.edu.udistrital.accionesud.ordenes.clientes.Cotizaciones;
import co.edu.udistrital.accionesud.ordenes.clientes.Fondos;
import co.edu.udistrital.accionesud.ordenes.clientes.Fondos.Comision;
import co.edu.udistrital.accionesud.ordenes.clientes.Fondos.Validacion;
import co.edu.udistrital.accionesud.ordenes.clientes.Mercados;
import co.edu.udistrital.accionesud.ordenes.clientes.Mercados.Accion;
import co.edu.udistrital.accionesud.ordenes.clientes.Mercados.Calendario;
import co.edu.udistrital.accionesud.ordenes.clientes.Mercados.EstadoMercado;
import co.edu.udistrital.accionesud.ordenes.clientes.Ms05Ordenes;
import co.edu.udistrital.accionesud.ordenes.dominio.LadoOrden;
import co.edu.udistrital.accionesud.ordenes.eventos.ConsumidorEventos;
import co.edu.udistrital.accionesud.ordenes.eventos.EventoInvalidoException;
import co.edu.udistrital.accionesud.ordenes.eventos.EventoRecibido;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

/** AUD-214: OrdenFirmada de ms12 entra a la saga como FIRMADA_COMISIONISTA (PostgreSQL real). */
@SpringBootTest
@AutoConfigureMockMvc
class OrdenesFirmadasIntegracionTest extends PruebaConPostgres {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private FirmasServicio firmas;

    @Autowired
    private ConsumidorEventos consumidor;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private JsonMapper json;

    @MockitoBean
    private Mercados mercados;

    @MockitoBean
    private Cotizaciones cotizaciones;

    @MockitoBean
    private Fondos fondos;

    @MockitoBean
    private Ms05Ordenes ms05;

    private UUID cliente;
    private final UUID comisionista = UUID.randomUUID();
    private final UUID reserva = UUID.randomUUID();

    @BeforeEach
    void preparar() {
        cliente = UUID.randomUUID();
        when(mercados.accion(anyString())).thenAnswer(i -> Optional.of(
            new Accion(i.getArgument(0), "Empresa " + i.getArgument(0), "NASDAQ", true)));
        when(mercados.estado("NASDAQ")).thenReturn(new EstadoMercado(true, null));
        when(mercados.calendario("NASDAQ")).thenReturn(new Calendario(ZoneId.of("America/New_York"), Set.of()));
        when(cotizaciones.ultimoPrecio(anyString())).thenReturn(Optional.of(new BigDecimal("200")));
        when(fondos.comision(anyString(), any())).thenAnswer(i -> {
            BigDecimal base = i.getArgument(1);
            return new Comision(base, new BigDecimal("2.00"),
                base.multiply(new BigDecimal("0.02")).setScale(2, RoundingMode.HALF_UP));
        });
        when(fondos.validar(any(), any(), anyString(), any(), any()))
            .thenReturn(new Validacion(true, new BigDecimal("10000"), BigDecimal.ZERO));
        when(fondos.reservar(any(), any(), any(), anyString(), anyString(), any(), any())).thenReturn(reserva);
    }

    private EventoRecibido firmada(UUID orden, String cantidad) {
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("eventId", UUID.randomUUID().toString());
        e.put("tipo", "OrdenFirmada");
        e.put("productor", "ms12");
        e.put("ordenId", orden.toString());
        e.put("usuarioId", cliente.toString());
        e.put("comisionistaId", comisionista.toString());
        e.put("ticker", "aapl");
        e.put("lado", "COMPRA");
        e.put("tipoOrden", "MARKET");
        e.put("cantidad", cantidad);
        e.put("mercadoCodigo", "NASDAQ");
        e.put("origen", "MANDATO");
        return EventoRecibido.de(json.valueToTree(e));
    }

    private List<String> estados(UUID orden) {
        return jdbc.sql("SELECT estado_nuevo FROM transicion_estado WHERE orden_id = :id "
                + "ORDER BY ocurrida_en, (estado_anterior IS NOT NULL)")
            .param("id", orden).query(String.class).list();
    }

    private String columna(UUID orden, String columna) {
        return jdbc.sql("SELECT " + columna + "::text FROM orden WHERE id = :id").param("id", orden)
            .query(String.class).single();
    }

    @Test
    void laOrdenFirmadaEntraALaSagaANombreDelClienteConElComisionista() throws Exception {
        UUID orden = UUID.randomUUID();

        assertThat(firmas.registrar(firmada(orden, "10"))).isEqualTo(FirmasServicio.Resultado.REGISTRADA);

        assertThat(columna(orden, "estado")).isEqualTo("ENVIADA");
        assertThat(columna(orden, "usuario_id")).isEqualTo(cliente.toString());
        assertThat(columna(orden, "comisionista_id")).isEqualTo(comisionista.toString());
        assertThat(estados(orden)).containsExactly("PENDIENTE", "FIRMADA_COMISIONISTA", "ENVIADA");
        verify(fondos).reservar(eq(orden), eq(cliente), eq(LadoOrden.COMPRA), eq("AAPL"), eq("NASDAQ"), any(),
            any());
        String lista = jdbc.sql("SELECT payload::text FROM outbox WHERE agregado_id = :id "
            + "AND tipo_evento = 'OrdenLista'").param("id", orden).query(String.class).single();
        assertThat(json.readTree(lista).path("comisionistaId").stringValue()).isEqualTo(comisionista.toString());

        // Repetido: no crea otra.
        assertThat(firmas.registrar(firmada(orden, "10"))).isEqualTo(FirmasServicio.Resultado.REPETIDA);

        mvc.perform(get("/interno/ordenes").param("ids", orden.toString(), UUID.randomUUID().toString()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].comisionistaId").value(comisionista.toString()))
            .andExpect(jsonPath("$[0].orden.estado").value("ENVIADA"));
    }

    @Test
    void sinFondosQuedaRechazadaConElMotivoYSinMercadoVaALaDlq() {
        when(fondos.validar(any(), any(), anyString(), any(), any()))
            .thenReturn(new Validacion(false, BigDecimal.TEN, BigDecimal.ZERO));
        UUID orden = UUID.randomUUID();

        assertThat(firmas.registrar(firmada(orden, "10"))).isEqualTo(FirmasServicio.Resultado.RECHAZADA);
        assertThat(columna(orden, "estado")).isEqualTo("RECHAZADA");
        assertThat(estados(orden)).containsExactly("PENDIENTE", "RECHAZADA");

        Map<String, Object> sinMercado = new LinkedHashMap<>();
        sinMercado.put("eventId", UUID.randomUUID().toString());
        sinMercado.put("tipo", "OrdenFirmada");
        sinMercado.put("ordenId", UUID.randomUUID().toString());
        sinMercado.put("usuarioId", cliente.toString());
        sinMercado.put("comisionistaId", comisionista.toString());
        sinMercado.put("ticker", "AAPL");
        sinMercado.put("lado", "COMPRA");
        sinMercado.put("cantidad", "10");
        assertThatThrownBy(() -> firmas.registrar(EventoRecibido.de(json.valueToTree(sinMercado))))
            .isInstanceOf(EventoInvalidoException.class);
    }

    @Test
    void elConsumidorEnrutaOrdenFirmadaYPrevisualizaParaMs12() throws Exception {
        UUID orden = UUID.randomUUID();
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("eventId", UUID.randomUUID().toString());
        e.put("tipo", "OrdenFirmada");
        e.put("ordenId", orden.toString());
        e.put("usuarioId", cliente.toString());
        e.put("comisionistaId", comisionista.toString());
        e.put("ticker", "MSFT");
        e.put("lado", "COMPRA");
        e.put("tipoOrden", "LIMIT");
        e.put("cantidad", "2");
        e.put("precioLimite", "150.00");
        e.put("mercadoCodigo", "NASDAQ");
        e.put("origen", "PLAN");
        consumidor.recibir(new Message(json.writeValueAsString(e).getBytes(StandardCharsets.UTF_8),
            new MessageProperties()));
        assertThat(columna(orden, "estado")).isEqualTo("ENVIADA");
        assertThat(columna(orden, "precio_limite")).isEqualTo("150.0000");

        mvc.perform(post("/interno/ordenes/previsualizar").contentType(MediaType.APPLICATION_JSON)
                .content("{\"usuarioId\":\"" + cliente + "\",\"orden\":{\"ticker\":\"AAPL\",\"lado\":\"COMPRA\","
                    + "\"tipo\":\"MARKET\",\"cantidad\":10}}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.valorEstimado").value(2000.00))
            .andExpect(jsonPath("$.suficiente").value(true));
    }
}
