package co.edu.udistrital.accionesud.ordenes.servicio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.never;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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
import co.edu.udistrital.accionesud.ordenes.clientes.ServicioNoDisponibleException;
import co.edu.udistrital.accionesud.ordenes.dominio.LadoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.RechazoOrdenException;
import co.edu.udistrital.accionesud.ordenes.eventos.EventoRecibido;
import co.edu.udistrital.accionesud.ordenes.servicio.EjecucionesServicio.Resultado;
import co.edu.udistrital.accionesud.ordenes.web.UsuarioAutenticado;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

/** La saga de compra y venta sobre PostgreSQL real, con ms02, ms03 y ms06 simulados. */
@SpringBootTest
@AutoConfigureMockMvc
class OrdenesIntegracionTest extends PruebaConPostgres {

    private static final String COMPRA_MARKET =
        "{\"ticker\":\"aapl\",\"lado\":\"COMPRA\",\"tipo\":\"MARKET\",\"cantidad\":10}";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private EjecucionesServicio ejecuciones;

    @Autowired
    private OrdenServicio ordenServicio;

    @Autowired
    private co.edu.udistrital.accionesud.ordenes.repositorio.SagaRepositorio saga;

    private SagaProgramada programada;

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

    private UUID usuario;
    private final UUID reserva = UUID.randomUUID();

    @BeforeEach
    void preparar() {
        usuario = UUID.randomUUID();
        when(mercados.accion(anyString())).thenAnswer(i -> Optional.of(
            new Accion(i.getArgument(0), "Empresa " + i.getArgument(0), "NASDAQ", true)));
        when(mercados.estado("NASDAQ")).thenReturn(new EstadoMercado(true, null));
        when(mercados.calendario("NASDAQ")).thenReturn(
            new Calendario(java.time.ZoneId.of("America/New_York"), java.util.Set.of()));
        when(cotizaciones.ultimoPrecio(anyString())).thenReturn(Optional.of(new BigDecimal("200")));
        when(fondos.comision(anyString(), any())).thenAnswer(i -> {
            BigDecimal base = i.getArgument(1);
            return new Comision(base, new BigDecimal("2.00"),
                base.multiply(new BigDecimal("0.02")).setScale(2, RoundingMode.HALF_UP));
        });
        when(fondos.validar(any(), any(), anyString(), any(), any()))
            .thenReturn(new Validacion(true, new BigDecimal("10000"), BigDecimal.ZERO));
        when(fondos.reservar(any(), any(), any(), anyString(), anyString(), any(), any())).thenReturn(reserva);
        programada = new SagaProgramada(saga, ordenServicio, mercados, java.time.Clock.systemUTC());
    }

    // ------------------------------------------------------------------ ayudas

    private MockHttpServletRequestBuilder como(MockHttpServletRequestBuilder p) {
        return p.header(UsuarioAutenticado.CABECERA_ID, usuario.toString())
            .header(UsuarioAutenticado.CABECERA_ROLES, "INVERSIONISTA")
            .header(UsuarioAutenticado.CABECERA_ESTADO, "ACTIVO");
    }

    private String crear(String cuerpo) throws Exception {
        String r = mvc.perform(como(post("/ordenes")).contentType(MediaType.APPLICATION_JSON).content(cuerpo))
            .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(r).path("id").stringValue();
    }

    private String estado(String orden) {
        return jdbc.sql("SELECT estado FROM orden WHERE id = CAST(:id AS UUID)").param("id", orden)
            .query(String.class).single();
    }

    private List<String> outbox(String orden) {
        return jdbc.sql("SELECT tipo_evento FROM outbox WHERE agregado_id = CAST(:id AS UUID) ORDER BY creado_en, id")
            .param("id", orden).query(String.class).list();
    }

    private Resultado evento(String tipo, String orden, Map<String, Object> datos) {
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("eventId", UUID.randomUUID().toString());
        cuerpo.put("tipo", tipo);
        cuerpo.put("productor", "ms05");
        cuerpo.put("ordenId", orden);
        cuerpo.putAll(datos);
        return ejecuciones.procesar(EventoRecibido.de(json.valueToTree(cuerpo)));
    }

    private static Map<String, Object> ejecucion(String cantidad, String precio) {
        return Map.of("cantidadEjecutada", cantidad, "precioEjecucion", precio, "ejecucionId",
            UUID.randomUUID().toString(), "ejecutadaEn", "2026-11-05T14:31:02Z");
    }

    // ------------------------------------------------------------------ previsualización

    @Test
    void previsualizaUnaCompraAMercadoConComisionYMargen() throws Exception {
        mvc.perform(como(post("/ordenes/previsualizar")).contentType(MediaType.APPLICATION_JSON)
                .content(COMPRA_MARKET))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.ticker").value("AAPL"))
            .andExpect(jsonPath("$.valorEstimado").value(2000.00))
            .andExpect(jsonPath("$.comision").value(40.00))
            .andExpect(jsonPath("$.totalEstimado").value(2040.00))
            .andExpect(jsonPath("$.montoAReservar").value(2080.80))
            .andExpect(jsonPath("$.suficiente").value(true))
            .andExpect(jsonPath("$.avisos[0]").value(Matchers.containsString("2 %")));
    }

    @Test
    void previsualizaUnaVentaLimitSinReservarDinero() throws Exception {
        mvc.perform(como(post("/ordenes/previsualizar")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"ticker\":\"MSFT\",\"lado\":\"VENTA\",\"tipo\":\"LIMIT\",\"cantidad\":3,"
                    + "\"precioLimite\":430}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.valorEstimado").value(1290.00))
            .andExpect(jsonPath("$.totalEstimado").value(1264.20))
            .andExpect(jsonPath("$.montoAReservar").doesNotExist());
    }

    @Test
    void rechazaDatosQueNoSePuedenOperar() throws Exception {
        mvc.perform(como(post("/ordenes/previsualizar")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"ticker\":\"AAPL\",\"lado\":\"COMPRA\",\"tipo\":\"LIMIT\",\"cantidad\":1}"))
            .andExpect(status().isUnprocessableContent())
            .andExpect(jsonPath("$.codigo").value("DATOS_INVALIDOS"));
        mvc.perform(como(post("/ordenes/previsualizar")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"ticker\":\"AAPL\",\"lado\":\"COMPRA\",\"tipo\":\"STOP_LOSS\",\"cantidad\":1}"))
            .andExpect(status().isUnprocessableContent());
        mvc.perform(como(post("/ordenes/previsualizar")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"ticker\":\"AAPL\",\"lado\":\"COMPRA\",\"tipo\":\"MARKET\",\"cantidad\":1.5}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errores.cantidad").exists());
        when(mercados.accion("ZZZZ")).thenReturn(Optional.empty());
        mvc.perform(como(post("/ordenes/previsualizar")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"ticker\":\"ZZZZ\",\"lado\":\"COMPRA\",\"tipo\":\"MARKET\",\"cantidad\":1}"))
            .andExpect(status().isUnprocessableContent())
            .andExpect(jsonPath("$.codigo").value("ACCION_NO_DISPONIBLE"));
        when(cotizaciones.ultimoPrecio("NOPX")).thenReturn(Optional.empty());
        mvc.perform(como(post("/ordenes/previsualizar")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"ticker\":\"NOPX\",\"lado\":\"COMPRA\",\"tipo\":\"MARKET\",\"cantidad\":1}"))
            .andExpect(status().isServiceUnavailable());
        mvc.perform(post("/ordenes/previsualizar").contentType(MediaType.APPLICATION_JSON).content(COMPRA_MARKET))
            .andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------ saga de compra

    @Test
    void conElMercadoAbiertoReservaEnviaYPublicaOrdenLista() throws Exception {
        String orden = crear(COMPRA_MARKET);

        assertThat(estado(orden)).isEqualTo("ENVIADA");
        verify(fondos).reservar(eq(UUID.fromString(orden)), eq(usuario), eq(LadoOrden.COMPRA), eq("AAPL"),
            eq("NASDAQ"), any(), eq(new BigDecimal("2080.80")));
        assertThat(outbox(orden)).containsExactlyInAnyOrder("OrdenEstadoCambiado", "OrdenCreada",
            "OrdenEstadoCambiado", "OrdenLista");
        String lista = jdbc.sql("SELECT payload::text FROM outbox WHERE agregado_id = CAST(:id AS UUID) "
            + "AND tipo_evento = 'OrdenLista'").param("id", orden).query(String.class).single();
        var cuerpo = json.readTree(lista);
        assertThat(cuerpo.path("clientOrderId").stringValue()).isEqualTo(orden);
        assertThat(cuerpo.path("reservaId").stringValue()).isEqualTo(reserva.toString());
        assertThat(cuerpo.path("cantidad").stringValue()).isEqualTo("10");

        mvc.perform(como(get("/ordenes/" + orden)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.estado").value("ENVIADA"))
            .andExpect(jsonPath("$.montoEstimado").value(2040.00))
            .andExpect(jsonPath("$.encolada").value(false));
        mvc.perform(como(get("/ordenes/" + orden + "/estados")))
            .andExpect(jsonPath("$.estados.length()").value(2))
            .andExpect(jsonPath("$.estados[1].estadoNuevo").value("ENVIADA"));
    }

    @Test
    void laMismaClaveDeIdempotenciaNoDuplicaLaOrden() throws Exception {
        String primera = json.readTree(mvc.perform(como(post("/ordenes")).header("Idempotency-Key", "k-1")
                .contentType(MediaType.APPLICATION_JSON).content(COMPRA_MARKET))
            .andReturn().getResponse().getContentAsString()).path("id").stringValue();
        String segunda = json.readTree(mvc.perform(como(post("/ordenes")).header("Idempotency-Key", "k-1")
                .contentType(MediaType.APPLICATION_JSON).content(COMPRA_MARKET))
            .andReturn().getResponse().getContentAsString()).path("id").stringValue();
        assertThat(segunda).isEqualTo(primera);
        verify(fondos, times(1)).reservar(any(), any(), any(), anyString(), anyString(), any(), any());
    }

    @Test
    void sinSaldoNoSeCreaLaOrden() throws Exception {
        when(fondos.validar(any(), any(), anyString(), any(), any()))
            .thenReturn(new Validacion(false, new BigDecimal("100.00"), new BigDecimal("2080.80")));
        mvc.perform(como(post("/ordenes")).contentType(MediaType.APPLICATION_JSON).content(COMPRA_MARKET))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("FONDOS_INSUFICIENTES"));
        mvc.perform(como(post("/ordenes")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"ticker\":\"AAPL\",\"lado\":\"VENTA\",\"tipo\":\"MARKET\",\"cantidad\":10}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("ACCIONES_INSUFICIENTES"));
        mvc.perform(como(get("/ordenes")))
            .andExpect(jsonPath("$.content.length()").value(0))
            .andExpect(jsonPath("$.totalElements").value(0));    }

    @Test
    void unRestringidoNoCreaOrdenes() throws Exception {
        mvc.perform(post("/ordenes").header(UsuarioAutenticado.CABECERA_ID, usuario.toString())
                .header(UsuarioAutenticado.CABECERA_ROLES, "INVERSIONISTA")
                .header(UsuarioAutenticado.CABECERA_ESTADO, "OPERACIONES_RESTRINGIDAS")
                .contentType(MediaType.APPLICATION_JSON).content(COMPRA_MARKET))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.codigo").value("SIN_PERMISO"));
    }

    @Test
    void siMs06RechazaLaReservaLaOrdenQuedaRechazada() throws Exception {
        when(fondos.reservar(any(), any(), any(), anyString(), anyString(), any(), any()))
            .thenThrow(new RechazoOrdenException("FONDOS_INSUFICIENTES", "Saldo insuficiente"));
        String orden = crear(COMPRA_MARKET);
        assertThat(estado(orden)).isEqualTo("RECHAZADA");
        assertThat(outbox(orden)).doesNotContain("OrdenLista");
    }

    @Test
    void siMs06NoRespondeSeReintentaYAlFinalSeRechaza() throws Exception {
        when(fondos.reservar(any(), any(), any(), anyString(), anyString(), any(), any()))
            .thenThrow(new ServicioNoDisponibleException("ms06 no respondió", null));
        String orden = crear(COMPRA_MARKET);
        assertThat(estado(orden)).isEqualTo("PENDIENTE");
        for (int i = 0; i < 3; i++) {
            ordenServicio.avanzar(UUID.fromString(orden));
        }
        assertThat(estado(orden)).isEqualTo("PENDIENTE");
        ordenServicio.avanzar(UUID.fromString(orden));
        assertThat(estado(orden)).isEqualTo("RECHAZADA");
    }

    // ------------------------------------------------------------------ mercado cerrado

    @Test
    void conElMercadoCerradoExigeConfirmarYLuegoLaLiberaAlAbrir() throws Exception {
        Instant apertura = Instant.now().plus(10, ChronoUnit.HOURS);
        when(mercados.estado("NASDAQ")).thenReturn(new EstadoMercado(false, apertura));

        mvc.perform(como(post("/ordenes")).contentType(MediaType.APPLICATION_JSON).content(COMPRA_MARKET))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("CONFIRMAR_ENCOLADO"));

        String orden = crear(COMPRA_MARKET.replace("}", ",\"confirmarEncolado\":true}"));
        assertThat(estado(orden)).isEqualTo("PENDIENTE");
        mvc.perform(como(get("/ordenes/pendientes")))
            .andExpect(jsonPath("$[0].encolada").value(true))
            .andExpect(jsonPath("$[0].expiraEn").isNotEmpty());
        // El saldo queda apartado desde que se confirma, aunque la orden espere en cola.
        verify(fondos, times(1)).reservar(eq(UUID.fromString(orden)), any(), any(), anyString(), anyString(),
            any(), eq(new BigDecimal("2080.80")));
        assertThat(outbox(orden)).doesNotContain("OrdenLista");

        // Aún cerrado: el programador no la toca.
        programada.ejecutar();
        assertThat(estado(orden)).isEqualTo("PENDIENTE");

        // MercadoAbierto adelanta la liberación y el programador la envía.
        when(mercados.estado("NASDAQ")).thenReturn(new EstadoMercado(true, null));
        assertThat(evento("MercadoAbierto", orden, Map.of("mercadoCodigo", "NASDAQ"))).isEqualTo(Resultado.APLICADO);
        programada.ejecutar();
        assertThat(estado(orden)).isEqualTo("ENVIADA");
        // Al liberarse usa la reserva que ya tenía: no reserva dos veces.
        verify(fondos, times(1)).reservar(any(), any(), any(), anyString(), anyString(), any(), any());
        assertThat(outbox(orden)).contains("OrdenLista");
    }

    @Test
    void siNoAlcanzaParaApartarAlEncolarQuedaRechazadaYFueraDeLaCola() throws Exception {
        when(mercados.estado("NASDAQ")).thenReturn(new EstadoMercado(false, Instant.now().plusSeconds(3600)));
        when(fondos.reservar(any(), any(), any(), anyString(), anyString(), any(), any()))
            .thenThrow(new RechazoOrdenException("FONDOS_INSUFICIENTES", "Saldo insuficiente"));
        String orden = crear(COMPRA_MARKET.replace("}", ",\"confirmarEncolado\":true}"));
        assertThat(estado(orden)).isEqualTo("RECHAZADA");
        assertThat(saga.liberarEn(UUID.fromString(orden))).isEmpty();
    }

    @Test
    void siMs06NoRespondeAlEncolarSeReintentaYSigueEnCola() throws Exception {
        when(mercados.estado("NASDAQ")).thenReturn(new EstadoMercado(false, Instant.now().plusSeconds(3600)));
        when(fondos.reservar(any(), any(), any(), anyString(), anyString(), any(), any()))
            .thenThrow(new ServicioNoDisponibleException("ms06 no respondió", null))
            .thenReturn(reserva);
        String orden = crear(COMPRA_MARKET.replace("}", ",\"confirmarEncolado\":true}"));
        assertThat(estado(orden)).isEqualTo("PENDIENTE");
        assertThat(saga.reservasPorReintentar(Instant.now().plusSeconds(60))).contains(UUID.fromString(orden));

        ordenServicio.avanzar(UUID.fromString(orden));
        assertThat(estado(orden)).isEqualTo("PENDIENTE");
        assertThat(saga.liberarEn(UUID.fromString(orden))).isPresent();
        assertThat(saga.reservasPorReintentar(Instant.now().plusSeconds(60))).doesNotContain(UUID.fromString(orden));
        assertThat(outbox(orden)).doesNotContain("OrdenLista");
    }

    @Test
    void aMedianocheExpiraLaColaVencidaYDevuelveLoApartado() throws Exception {
        when(mercados.estado("NASDAQ")).thenReturn(new EstadoMercado(false, Instant.now().plusSeconds(3600)));
        String orden = crear(COMPRA_MARKET.replace("}", ",\"confirmarEncolado\":true}"));
        Instant expira = jdbc.sql("SELECT expira_en FROM orden WHERE id = CAST(:id AS UUID)").param("id", orden)
            .query(java.time.OffsetDateTime.class).single().toInstant();
        // Dos días hábiles completos: nunca antes de 48 h ni después de 5 días (fin de semana).
        assertThat(expira).isBetween(Instant.now().plus(1, ChronoUnit.DAYS), Instant.now().plus(6, ChronoUnit.DAYS));

        // Antes del vencimiento no la toca.
        assertThat(ordenServicio.expirarVencidas(expira.minusSeconds(1))).isZero();
        assertThat(estado(orden)).isEqualTo("PENDIENTE");

        assertThat(ordenServicio.expirarVencidas(expira)).isEqualTo(1);
        assertThat(estado(orden)).isEqualTo("EXPIRADA");
        assertThat(saga.liberarEn(UUID.fromString(orden))).isEmpty();
        verify(fondos).liberar(reserva);
        String cancelada = jdbc.sql("SELECT payload::text FROM outbox WHERE agregado_id = CAST(:id AS UUID) "
            + "AND tipo_evento = 'OrdenCancelada'").param("id", orden).query(String.class).single();
        assertThat(json.readTree(cancelada).path("motivo").stringValue()).isEqualTo("VENCIMIENTO");

        // Ya expirada: ni se libera al abrir ni se vuelve a expirar.
        when(mercados.estado("NASDAQ")).thenReturn(new EstadoMercado(true, null));
        programada.ejecutar();
        assertThat(estado(orden)).isEqualTo("EXPIRADA");
        assertThat(ordenServicio.expirarVencidas(expira.plusSeconds(3600))).isZero();
    }

    @Test
    void lasOrdenesConElMercadoAbiertoNoVencenEnMs04() throws Exception {
        String orden = crear(COMPRA_MARKET);
        assertThat(jdbc.sql("SELECT expira_en FROM orden WHERE id = CAST(:id AS UUID)").param("id", orden)
            .query(java.time.OffsetDateTime.class).optional()).isEmpty();
    }

    @Test
    void sinCalendarioDeMs02ElVencimientoSoloDescuentaFinesDeSemana() throws Exception {
        when(mercados.estado("NASDAQ")).thenReturn(new EstadoMercado(false, Instant.now().plusSeconds(3600)));
        when(mercados.calendario("NASDAQ")).thenThrow(new ServicioNoDisponibleException("ms02 caído", null));
        String orden = crear(COMPRA_MARKET.replace("}", ",\"confirmarEncolado\":true}"));
        assertThat(estado(orden)).isEqualTo("PENDIENTE");
        mvc.perform(como(get("/ordenes/" + orden))).andExpect(jsonPath("$.expiraEn").isNotEmpty());
    }

    // ------------------------------------------------------------------ capacidad

    @Test
    void diceCuantoPuedeComprarYVender() throws Exception {
        when(fondos.validar(any(), eq(LadoOrden.COMPRA), anyString(), any(), any()))
            .thenReturn(new Validacion(true, new BigDecimal("1000.00"), BigDecimal.ZERO));
        when(fondos.validar(any(), eq(LadoOrden.VENTA), anyString(), any(), any()))
            .thenReturn(new Validacion(true, new BigDecimal("12.5"), BigDecimal.ONE));

        mvc.perform(como(get("/ordenes/capacidad").param("ticker", "aapl")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.ticker").value("AAPL"))
            .andExpect(jsonPath("$.tipo").value("MARKET"))
            .andExpect(jsonPath("$.margenPct").value(2))
            .andExpect(jsonPath("$.porcentajeComision").value(2.00))
            .andExpect(jsonPath("$.saldoDisponible").value(1000.00))
            .andExpect(jsonPath("$.maximoCompra").value(4))
            .andExpect(jsonPath("$.montoMaximoCompra").value(832.32))
            .andExpect(jsonPath("$.maximoVenta").value(12));

        mvc.perform(como(get("/ordenes/capacidad").param("ticker", "AAPL").param("tipo", "LIMIT")
                .param("precioLimite", "100")))
            .andExpect(jsonPath("$.margenPct").value(0))
            .andExpect(jsonPath("$.maximoCompra").value(9));

        mvc.perform(como(get("/ordenes/capacidad").param("ticker", "AAPL").param("tipo", "LIMIT")))
            .andExpect(status().isUnprocessableContent());
        mvc.perform(como(get("/ordenes/capacidad").param("ticker", "AAPL").param("tipo", "STOP_LOSS")))
            .andExpect(status().isOk());
        mvc.perform(como(get("/ordenes/capacidad").param("ticker", "AAPL").param("tipo", "TAKE_PROFIT")))
            .andExpect(status().isUnprocessableContent());
        when(mercados.accion("ZZZZ")).thenReturn(Optional.empty());
        mvc.perform(como(get("/ordenes/capacidad").param("ticker", "ZZZZ")))
            .andExpect(status().isUnprocessableContent());
        when(cotizaciones.ultimoPrecio("NOPX")).thenReturn(Optional.empty());
        mvc.perform(como(get("/ordenes/capacidad").param("ticker", "NOPX")))
            .andExpect(status().isServiceUnavailable());
        mvc.perform(get("/ordenes/capacidad").param("ticker", "AAPL")).andExpect(status().isUnauthorized());
    }

    private static Ms05Ordenes.EstadoExterno broker(String estado, boolean solicitada, String ejecutada,
            String pendiente) {
        return new Ms05Ordenes.EstadoExterno(estado, solicitada, new BigDecimal(ejecutada), new BigDecimal(pendiente));
    }

    private static final org.springframework.test.web.servlet.ResultMatcher NO_CANCELABLE =
        jsonPath("$.codigo").value("NO_CANCELABLE");

    @Test
    void seCancelaUnaOrdenEnColaYOtraEnviadaSinEjecuciones() throws Exception {
        when(mercados.estado("NASDAQ")).thenReturn(new EstadoMercado(false, Instant.now().plusSeconds(3600)));
        String enCola = crear(COMPRA_MARKET.replace("}", ",\"confirmarEncolado\":true}"));
        mvc.perform(como(post("/ordenes/" + enCola + "/cancelar")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.estado").value("CANCELADA"))
            .andExpect(jsonPath("$.encolada").value(false));
        assertThat(outbox(enCola)).contains("OrdenCancelada");

        when(mercados.estado("NASDAQ")).thenReturn(new EstadoMercado(true, null));
        String enviada = crear(COMPRA_MARKET);
        UUID id = UUID.fromString(enviada);
        when(ms05.estado(id)).thenReturn(broker("accepted", false, "0", "10"));
        when(ms05.cancelar(id)).thenReturn(broker("canceled", true, "0", "10"));
        mvc.perform(como(post("/ordenes/" + enviada + "/cancelar")))
            .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("CANCELADA"));
        assertThat(estado(enviada)).isEqualTo("CANCELADA");
        assertThat(outbox(enviada)).contains("OrdenCancelada");

        // Reintento: idempotente, no consulta otra vez al broker ni repite el evento.
        mvc.perform(como(post("/ordenes/" + enviada + "/cancelar")))
            .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("CANCELADA"));
        verify(ms05, times(1)).cancelar(id);
        assertThat(outbox(enviada).stream().filter("OrdenCancelada"::equals).count()).isEqualTo(1);
    }

    @Test
    void cancelarUnaOrdenParcialConservaLoEjecutado() throws Exception {
        String orden = crear(COMPRA_MARKET);
        assertThat(evento("OrdenEjecucionParcial", orden, ejecucion("4", "199.50"))).isEqualTo(Resultado.APLICADO);
        UUID id = UUID.fromString(orden);
        when(ms05.estado(id)).thenReturn(broker("partially_filled", false, "4", "6"));
        when(ms05.cancelar(id)).thenReturn(broker("canceled", true, "4", "6"));

        mvc.perform(como(post("/ordenes/" + orden + "/cancelar")))
            .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("CANCELADA"));

        assertThat(outbox(orden)).contains("OrdenCancelada");
        mvc.perform(como(get("/ordenes/" + orden))).andExpect(jsonPath("$.cantidadEjecutada").value(4));
    }

    @Test
    void noSeCancelaUnaOrdenYaEjecutadaEnElBroker() throws Exception {
        String orden = crear(COMPRA_MARKET);
        UUID id = UUID.fromString(orden);
        when(ms05.estado(id)).thenReturn(broker("filled", false, "10", "0"));

        mvc.perform(como(post("/ordenes/" + orden + "/cancelar")))
            .andExpect(status().isConflict()).andExpect(NO_CANCELABLE);

        verify(ms05, never()).cancelar(id);
        assertThat(estado(orden)).isEqualTo("ENVIADA");
        assertThat(outbox(orden)).doesNotContain("OrdenCancelada");
    }

    @Test
    void siElBrokerEjecutaDuranteLaCancelacionGanaElBroker() throws Exception {
        String orden = crear(COMPRA_MARKET);
        UUID id = UUID.fromString(orden);
        when(ms05.estado(id)).thenReturn(broker("accepted", false, "0", "10"));
        when(ms05.cancelar(id)).thenThrow(new RechazoOrdenException(RechazoOrdenException.NO_CANCELABLE,
            "ya ejecutada"));

        mvc.perform(como(post("/ordenes/" + orden + "/cancelar")))
            .andExpect(status().isConflict()).andExpect(NO_CANCELABLE);

        assertThat(estado(orden)).isEqualTo("ENVIADA");
        assertThat(outbox(orden)).doesNotContain("OrdenCancelada");

        // Variante: ms05 responde 200 pero la orden ya quedó filled.
        String otra = crear(COMPRA_MARKET);
        UUID idOtra = UUID.fromString(otra);
        when(ms05.estado(idOtra)).thenReturn(broker("accepted", false, "0", "10"));
        when(ms05.cancelar(idOtra)).thenReturn(broker("filled", true, "10", "0"));
        mvc.perform(como(post("/ordenes/" + otra + "/cancelar")))
            .andExpect(status().isConflict()).andExpect(NO_CANCELABLE);
        assertThat(estado(otra)).isEqualTo("ENVIADA");
    }

    @Test
    void cancelacionPendienteNoCancelaLaOrden() throws Exception {
        String orden = crear(COMPRA_MARKET);
        UUID id = UUID.fromString(orden);
        when(ms05.estado(id)).thenReturn(broker("accepted", false, "0", "10"));
        when(ms05.cancelar(id)).thenReturn(broker("pending_cancel", true, "0", "10"));

        mvc.perform(como(post("/ordenes/" + orden + "/cancelar")))
            .andExpect(status().isAccepted()).andExpect(jsonPath("$.estado").value("ENVIADA"));

        assertThat(estado(orden)).isEqualTo("ENVIADA");
        assertThat(outbox(orden)).doesNotContain("OrdenCancelada");
    }

    // ------------------------------------------------------------------ CancelacionBrokerConfirmada (S5-05)

    private static Map<String, Object> confirmacion(String ejecutada, String pendiente) {
        return Map.of("cantidadEjecutada", ejecutada, "cantidadPendiente", pendiente,
            "fechaConfirmacion", "2026-11-13T15:00:00Z");
    }

    @Test
    void laConfirmacionDelBrokerCierraUnaCancelacionPendiente() throws Exception {
        String orden = crear(COMPRA_MARKET);
        UUID id = UUID.fromString(orden);
        when(ms05.estado(id)).thenReturn(broker("accepted", false, "0", "10"));
        when(ms05.cancelar(id)).thenReturn(broker("pending_cancel", true, "0", "10"));
        mvc.perform(como(post("/ordenes/" + orden + "/cancelar"))).andExpect(status().isAccepted());
        assertThat(estado(orden)).isEqualTo("ENVIADA");

        assertThat(evento("CancelacionBrokerConfirmada", orden, confirmacion("0", "10")))
            .isEqualTo(Resultado.APLICADO);

        assertThat(estado(orden)).isEqualTo("CANCELADA");
        assertThat(outbox(orden).stream().filter("OrdenCancelada"::equals).count()).isEqualTo(1);
    }

    @Test
    void laConfirmacionDeUnaOrdenParcialCancelaSoloElRemanente() throws Exception {
        String orden = crear(COMPRA_MARKET);
        assertThat(evento("OrdenEjecucionParcial", orden, ejecucion("4", "199.50"))).isEqualTo(Resultado.APLICADO);

        assertThat(evento("CancelacionBrokerConfirmada", orden, confirmacion("4", "6")))
            .isEqualTo(Resultado.APLICADO);

        assertThat(estado(orden)).isEqualTo("CANCELADA");
        assertThat(outbox(orden)).contains("OrdenCancelada");
        mvc.perform(como(get("/ordenes/" + orden))).andExpect(jsonPath("$.cantidadEjecutada").value(4));
    }

    @Test
    void laConfirmacionRepetidaOTardiaNoCancelaDosVeces() throws Exception {
        String orden = crear(COMPRA_MARKET);
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("eventId", UUID.randomUUID().toString());
        cuerpo.put("tipo", "CancelacionBrokerConfirmada");
        cuerpo.put("productor", "ms05");
        cuerpo.put("ordenId", orden);
        cuerpo.putAll(confirmacion("0", "10"));
        EventoRecibido mismo = EventoRecibido.de(json.valueToTree(cuerpo));

        assertThat(ejecuciones.procesar(mismo)).isEqualTo(Resultado.APLICADO);
        assertThat(ejecuciones.procesar(mismo)).isEqualTo(Resultado.REPETIDO);
        // Otro evento distinto sobre una orden que ya es final: se ignora.
        assertThat(evento("CancelacionBrokerConfirmada", orden, confirmacion("0", "10")))
            .isEqualTo(Resultado.IGNORADO);

        assertThat(outbox(orden).stream().filter("OrdenCancelada"::equals).count()).isEqualTo(1);
    }

    @Test
    void laConfirmacionNoAfectaUnaOrdenYaEjecutadaNiUnaDesconocida() throws Exception {
        String orden = crear(COMPRA_MARKET);
        assertThat(evento("OrdenEjecutada", orden, ejecucion("10", "199.50"))).isEqualTo(Resultado.APLICADO);

        assertThat(evento("CancelacionBrokerConfirmada", orden, confirmacion("10", "0")))
            .isEqualTo(Resultado.IGNORADO);
        assertThat(estado(orden)).isEqualTo("EJECUTADA");
        assertThat(outbox(orden)).doesNotContain("OrdenCancelada");

        assertThat(evento("CancelacionBrokerConfirmada", UUID.randomUUID().toString(), confirmacion("0", "10")))
            .isEqualTo(Resultado.IGNORADO);
    }

    @Test
    void brokerNoDisponibleNoCancelaLaOrden() throws Exception {
        String orden = crear(COMPRA_MARKET);
        UUID id = UUID.fromString(orden);
        when(ms05.estado(id)).thenReturn(broker("accepted", false, "0", "10"));
        when(ms05.cancelar(id)).thenThrow(new ServicioNoDisponibleException("ms05 no respondió", null));

        mvc.perform(como(post("/ordenes/" + orden + "/cancelar"))).andExpect(status().isServiceUnavailable());

        assertThat(estado(orden)).isEqualTo("ENVIADA");
        assertThat(outbox(orden)).doesNotContain("OrdenCancelada");
    }

    // ------------------------------------------------------------------ ejecuciones de ms05

    @Test
    void ejecucionParcialYTotalLlevanLaOrdenAEjecutada() throws Exception {
        String orden = crear(COMPRA_MARKET);

        assertThat(evento("OrdenEjecucionParcial", orden, ejecucion("4", "199.50"))).isEqualTo(Resultado.APLICADO);
        assertThat(estado(orden)).isEqualTo("EN_EJECUCION");
        mvc.perform(como(get("/ordenes/" + orden))).andExpect(jsonPath("$.cantidadEjecutada").value(4));

        Map<String, Object> ultima = new LinkedHashMap<>(ejecucion("6", "200.50"));
        ultima.put("eventId", UUID.randomUUID().toString());
        ultima.put("tipo", "OrdenEjecutada");
        ultima.put("ordenId", orden);
        EventoRecibido mismo = EventoRecibido.de(json.valueToTree(ultima));
        assertThat(ejecuciones.procesar(mismo)).isEqualTo(Resultado.APLICADO);
        assertThat(ejecuciones.procesar(mismo)).isEqualTo(Resultado.REPETIDO);
        assertThat(estado(orden)).isEqualTo("EJECUTADA");

        mvc.perform(como(get("/ordenes/" + orden)))
            .andExpect(jsonPath("$.cantidadEjecutada").value(10))
            .andExpect(jsonPath("$.precioPromedio").value(200.1));
        mvc.perform(como(get("/ordenes")).param("estado", "EJECUTADA"))
            .andExpect(jsonPath("$.content[0].id").value(orden))
            .andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(como(get("/ordenes")).param("ticker", "aapl"))
            .andExpect(jsonPath("$.content[0].ticker").value("AAPL"));
        // Una orden terminada ignora eventos tardíos.
        assertThat(evento("OrdenRechazada", orden, Map.of("motivo", "tarde"))).isEqualTo(Resultado.IGNORADO);
    }

    @Test
    void unRechazoDelBrokerOUnaFallaDeEnvioCierranLaOrden() throws Exception {
        String rechazada = crear(COMPRA_MARKET);
        evento("OrdenRechazada", rechazada, Map.of("origen", "BROKER", "motivo", "insufficient buying power"));
        assertThat(estado(rechazada)).isEqualTo("RECHAZADA");
        mvc.perform(como(get("/ordenes/" + rechazada)))
            .andExpect(jsonPath("$.motivo").value(Matchers.containsString("insufficient buying power")));

        String fallida = crear(COMPRA_MARKET);
        evento("OrdenRechazada", fallida, Map.of("origen", "ENVIO", "motivo", "sin cuenta en el broker"));
        assertThat(estado(fallida)).isEqualTo("FALLIDA");

        String parcial = crear(COMPRA_MARKET);
        evento("OrdenEjecucionParcial", parcial, ejecucion("2", "200"));
        evento("OrdenRechazada", parcial, Map.of("origen", "BROKER", "motivo", "expired"));
        assertThat(estado(parcial)).isEqualTo("CANCELADA");

        assertThat(evento("OrdenEjecutada", UUID.randomUUID().toString(), ejecucion("1", "1")))
            .isEqualTo(Resultado.IGNORADO);
        assertThat(evento("UsuarioEstadoCambiado", rechazada, Map.of())).isEqualTo(Resultado.IGNORADO);
    }

    @Test
    void cadaUsuarioSoloVeSusOrdenes() throws Exception {
        String orden = crear(COMPRA_MARKET);
        usuario = UUID.randomUUID();
        mvc.perform(como(get("/ordenes/" + orden))).andExpect(status().isNotFound());
        mvc.perform(como(get("/ordenes/" + orden + "/estados"))).andExpect(status().isNotFound());
        mvc.perform(como(get("/ordenes/pendientes"))).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void creaStopLossYPublicaSuPrecioStop() throws Exception {
        String orden = crear("{\"ticker\":\"AAPL\",\"lado\":\"VENTA\",\"tipo\":\"STOP_LOSS\","
            + "\"cantidad\":1,\"precioStop\":190}");
        assertThat(jdbc.sql("SELECT precio_stop FROM orden WHERE id = CAST(:id AS UUID)")
            .param("id", orden).query(BigDecimal.class).single()).isEqualByComparingTo("190");
        assertThat(jdbc.sql("SELECT payload::text FROM outbox WHERE agregado_id = CAST(:id AS UUID) "
            + "AND tipo_evento = 'OrdenLista'").param("id", orden).query(String.class).single())
            .contains("precioStop").contains("190");
    }

    // ------------------------------------------------------------------ En Revisión (AUD-171)

    private String encolarEn(String mercado, String ticker) throws Exception {
        String simbolo = ticker.toUpperCase(java.util.Locale.ROOT);
        when(mercados.accion(simbolo))
            .thenReturn(Optional.of(new Accion(simbolo, "Empresa " + simbolo, mercado, true)));
        when(mercados.estado(mercado)).thenReturn(new EstadoMercado(false, Instant.now().plusSeconds(3600)));
        when(mercados.calendario(mercado)).thenReturn(
            new Calendario(java.time.ZoneId.of("America/New_York"), java.util.Set.of()));
        return crear(COMPRA_MARKET.replace("aapl", ticker).replace("}", ",\"confirmarEncolado\":true}"));
    }

    /** Deja canceladas las órdenes de la prueba: la base es compartida y el vencimiento las contaría. */
    private void descartar(String... ordenes) throws Exception {
        for (String orden : ordenes) {
            mvc.perform(como(post("/ordenes/" + orden + "/cancelar"))).andExpect(status().isOk());
        }
    }

    private Resultado horarioCambiado(String mercado) {
        return evento("HorarioMercadoCambiado", null, Map.of("mercadoCodigo", mercado, "fecha", "2026-11-27",
            "tipoHorario", "FERIADO", "motivo", "Día de Acción de Gracias"));
    }

    @Test
    void unCambioDeHorarioPasaLasEncoladasDeEseMercadoAEnRevision() throws Exception {
        String nasdaq = encolarEn("NASDAQ", "msft");
        String nyse = encolarEn("NYSE", "ibm");

        assertThat(horarioCambiado("NASDAQ")).isEqualTo(Resultado.APLICADO);
        assertThat(estado(nasdaq)).isEqualTo("EN_REVISION");
        // Otro mercado no se afecta.
        assertThat(estado(nyse)).isEqualTo("PENDIENTE");
        assertThat(outbox(nasdaq)).contains("OrdenEstadoCambiado");
        mvc.perform(como(get("/ordenes")).param("estado", "EN_REVISION"))
            .andExpect(jsonPath("$.content.length()").value(1))
            .andExpect(jsonPath("$.content[0].id").value(nasdaq))
            .andExpect(jsonPath("$.content[0].motivo", Matchers.containsString("2026-11-27")));

        // En revisión no se libera aunque el mercado abra.
        when(mercados.estado("NASDAQ")).thenReturn(new EstadoMercado(true, null));
        programada.ejecutar();
        assertThat(estado(nasdaq)).isEqualTo("EN_REVISION");
        // Otro cambio sin órdenes en cola de ese mercado no hace nada.
        assertThat(horarioCambiado("NASDAQ")).isEqualTo(Resultado.IGNORADO);
        descartar(nasdaq, nyse);
    }

    @Test
    void reconfirmarLaDevuelveALaColaConElHorarioNuevoYAlAbrirSeEnvia() throws Exception {
        String orden = encolarEn("NASDAQ", "msft");
        horarioCambiado("NASDAQ");
        Instant nuevaApertura = Instant.now().plus(2, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS);
        when(mercados.estado("NASDAQ")).thenReturn(new EstadoMercado(false, nuevaApertura));

        mvc.perform(como(post("/ordenes/" + orden + "/reconfirmar")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.estado").value("PENDIENTE"))
            .andExpect(jsonPath("$.encolada").value(true));
        assertThat(saga.liberarEn(UUID.fromString(orden))).contains(nuevaApertura);
        // Reconfirmar de nuevo: ya no está en revisión.
        mvc.perform(como(post("/ordenes/" + orden + "/reconfirmar")))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.codigo").value("NO_EN_REVISION"));

        // Abre: se adelanta la liberación y se envía con la reserva que ya tenía.
        when(mercados.estado("NASDAQ")).thenReturn(new EstadoMercado(true, null));
        evento("MercadoAbierto", orden, Map.of("mercadoCodigo", "NASDAQ"));
        programada.ejecutar();
        assertThat(estado(orden)).isEqualTo("ENVIADA");
        verify(fondos, times(1)).reservar(any(), any(), any(), anyString(), anyString(), any(), any());
    }

    @Test
    void reconfirmarConElMercadoAbiertoLaEnviaEnLaSiguienteVuelta() throws Exception {
        String orden = encolarEn("NASDAQ", "msft");
        horarioCambiado("NASDAQ");
        when(mercados.estado("NASDAQ")).thenReturn(new EstadoMercado(true, null));
        mvc.perform(como(post("/ordenes/" + orden + "/reconfirmar"))).andExpect(status().isOk());
        programada.ejecutar();
        assertThat(estado(orden)).isEqualTo("ENVIADA");
    }

    @Test
    void cancelarUnaOrdenEnRevisionDevuelveLoApartado() throws Exception {
        String orden = encolarEn("NASDAQ", "msft");
        horarioCambiado("NASDAQ");
        mvc.perform(como(post("/ordenes/" + orden + "/cancelar")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.estado").value("CANCELADA"));
        verify(fondos).liberar(reserva);
        assertThat(outbox(orden)).contains("OrdenCancelada");
        assertThat(saga.liberarEn(UUID.fromString(orden))).isEmpty();
    }

    @Test
    void reconfirmarRespetaElDuenoYElEstadoYSinMs02NoCambiaNada() throws Exception {
        String orden = encolarEn("NASDAQ", "msft");
        // Aún PENDIENTE: no se reconfirma.
        mvc.perform(como(post("/ordenes/" + orden + "/reconfirmar"))).andExpect(status().isConflict());
        horarioCambiado("NASDAQ");
        // Otro usuario no la ve.
        UUID dueno = usuario;
        usuario = UUID.randomUUID();
        mvc.perform(como(post("/ordenes/" + orden + "/reconfirmar"))).andExpect(status().isNotFound());
        usuario = dueno;
        when(mercados.estado("NASDAQ")).thenThrow(new ServicioNoDisponibleException("ms02 caído", null));
        mvc.perform(como(post("/ordenes/" + orden + "/reconfirmar"))).andExpect(status().isServiceUnavailable());
        assertThat(estado(orden)).isEqualTo("EN_REVISION");
        descartar(orden);
    }

    @Test
    void unaOrdenEnRevisionSinResolverVenceYDevuelveLoApartado() throws Exception {
        String orden = encolarEn("NASDAQ", "msft");
        horarioCambiado("NASDAQ");
        Instant expira = jdbc.sql("SELECT expira_en FROM orden WHERE id = CAST(:id AS UUID)").param("id", orden)
            .query(java.time.OffsetDateTime.class).single().toInstant();
        assertThat(ordenServicio.expirarVencidas(expira)).isPositive();
        assertThat(estado(orden)).isEqualTo("EXPIRADA");
        verify(fondos).liberar(reserva);
    }

    @Test
    void laDocumentacionIncluyeLasRutas() throws Exception {
        mvc.perform(get("/docs/openapi.json"))
            .andExpect(status().isOk())
            .andExpect(content().string(Matchers.containsString("/ordenes/previsualizar")))
            .andExpect(content().string(Matchers.containsString("/ordenes/{id}/reconfirmar")));
    }
}
