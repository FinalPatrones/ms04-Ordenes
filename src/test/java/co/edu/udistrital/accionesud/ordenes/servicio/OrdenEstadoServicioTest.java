package co.edu.udistrital.accionesud.ordenes.servicio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import co.edu.udistrital.accionesud.ordenes.dominio.ActorOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.EventoOutbox;
import co.edu.udistrital.accionesud.ordenes.dominio.Orden;
import co.edu.udistrital.accionesud.ordenes.dominio.OrdenNoEncontradaException;
import co.edu.udistrital.accionesud.ordenes.dominio.TransicionInvalidaException;
import co.edu.udistrital.accionesud.ordenes.eventos.FabricaEventos;
import co.edu.udistrital.accionesud.ordenes.integracion.Ms03CotizacionCliente;
import co.edu.udistrital.accionesud.ordenes.repositorio.OrdenRepositorio;
import co.edu.udistrital.accionesud.ordenes.repositorio.OutboxRepositorio;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class OrdenEstadoServicioTest {

  private static final Instant AHORA = Instant.parse("2026-11-03T12:00:00Z");
  private static final UUID USUARIO_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

  private final JsonMapper json = JsonMapper.builder().build();
  private OrdenRepositorio ordenes;
  private OutboxRepositorio outbox;
  private Ms03CotizacionCliente cotizaciones;
  private OrdenEstadoServicio servicio;

  @BeforeEach
  void preparar() {
    ordenes = mock(OrdenRepositorio.class);
    outbox = mock(OutboxRepositorio.class);
    cotizaciones = mock(Ms03CotizacionCliente.class);
    servicio =
        new OrdenEstadoServicio(
            ordenes,
            outbox,
            new FabricaEventos(json),
            Clock.fixed(AHORA, ZoneOffset.UTC),
            cotizaciones);
    when(ordenes.save(any(Orden.class))).thenAnswer(invocacion -> invocacion.getArgument(0));
  }

  @Test
  void crearDejaLaOrdenPendienteConPrecioReferenciaYEventoDeCreacion() {
    when(cotizaciones.consultar("AAPL"))
        .thenReturn(
            new Ms03CotizacionCliente.CotizacionReferencia(
                new BigDecimal("227.48"), Instant.parse("2026-11-03T11:59:59Z")));

    Orden orden = servicio.crear(USUARIO_ID, "AAPL");

    assertThat(orden.getEstado()).isEqualTo(EstadoOrden.PENDIENTE);
    assertThat(orden.getPrecioReferencia()).isEqualByComparingTo("227.48");
    assertThat(orden.getCotizacionEn()).isEqualTo(Instant.parse("2026-11-03T11:59:59Z"));
    assertThat(orden.getTransiciones())
        .singleElement()
        .satisfies(
            transicion -> {
              assertThat(transicion.getEstadoAnterior()).isNull();
              assertThat(transicion.getEstadoNuevo()).isEqualTo(EstadoOrden.PENDIENTE);
            });
    verify(ordenes).save(orden);
    ArgumentCaptor<EventoOutbox> captor = ArgumentCaptor.forClass(EventoOutbox.class);
    verify(outbox).save(captor.capture());
    assertThat(captor.getValue().getTipoEvento()).isEqualTo("OrdenCreada");
    assertThat(captor.getValue().getPayload()).contains("\"precioReferencia\":227.48");
    assertThat(captor.getValue().getPayload())
        .contains("\"cotizacionEn\":\"2026-11-03T11:59:59Z\"");
    verify(cotizaciones).consultar("AAPL");
  }

  @Test
  void noConsultaMs03CuandoLosDatosLocalesSonInvalidos() {
    assertThatThrownBy(
            () ->
                servicio.crearOrden(
                    USUARIO_ID,
                    "AAPL",
                    co.edu.udistrital.accionesud.ordenes.dominio.TipoOrden.LIMITE,
                    co.edu.udistrital.accionesud.ordenes.dominio.LadoOrden.COMPRA,
                    10,
                    null,
                    null,
                    co.edu.udistrital.accionesud.ordenes.dominio.VigenciaOrden.DIA))
        .isInstanceOf(IllegalArgumentException.class);

    verify(cotizaciones, never()).consultar(any());
    verify(ordenes, never()).save(any());
    verify(outbox, never()).save(any());
  }

  @Test
  void cambiarEstadoGuardaLaTransicionYElEventoEnElOutbox() {
    Orden orden =
        Orden.nueva(
            USUARIO_ID,
            "AAPL",
            ActorOrden.USUARIO,
            USUARIO_ID.toString(),
            "Creación de la orden.",
            AHORA);
    when(ordenes.findById(orden.getId())).thenReturn(Optional.of(orden));

    servicio.cambiarEstado(
        orden.getId(),
        EstadoOrden.FIRMADA_COMISIONISTA,
        ActorOrden.USUARIO,
        USUARIO_ID.toString(),
        "Firma de la orden.");

    assertThat(orden.getEstado()).isEqualTo(EstadoOrden.FIRMADA_COMISIONISTA);
    verify(ordenes).save(orden);
    ArgumentCaptor<EventoOutbox> captor = ArgumentCaptor.forClass(EventoOutbox.class);
    verify(outbox).save(captor.capture());
    EventoOutbox evento = captor.getValue();
    assertThat(evento.getTipoEvento()).isEqualTo("OrdenEstadoCambiado");
    assertThat(evento.getAgregadoTipo()).isEqualTo("Orden");
    assertThat(evento.getAgregadoId()).isEqualTo(orden.getId());
    assertThat(evento.getCreadoEn()).isEqualTo(AHORA);
    assertThat(evento.getPublicadoEn()).isNull();

    JsonNode payload = json.readTree(evento.getPayload());
    assertThat(payload.get("eventId").asString()).isEqualTo(evento.getId().toString());
    assertThat(payload.get("tipo").asString()).isEqualTo("OrdenEstadoCambiado");
    assertThat(payload.get("version").asInt()).isEqualTo(1);
    assertThat(payload.get("productor").asString()).isEqualTo("ms04");
    assertThat(payload.get("ocurridoEn").asString()).isEqualTo(AHORA.toString());
    assertThat(payload.get("ordenId").asString()).isEqualTo(orden.getId().toString());
    assertThat(payload.get("usuarioId").asString()).isEqualTo(USUARIO_ID.toString());
    assertThat(payload.get("estadoAnterior").asString()).isEqualTo("PENDIENTE");
    assertThat(payload.get("estadoNuevo").asString()).isEqualTo("FIRMADA_COMISIONISTA");
    assertThat(payload.get("actor").asString()).isEqualTo("USUARIO");
    assertThat(payload.get("actorId").asString()).isEqualTo(USUARIO_ID.toString());
    assertThat(payload.get("motivo").asString()).isEqualTo("Firma de la orden.");
  }

  @Test
  void unaTransicionInvalidaNoGuardaNada() {
    Orden orden =
        Orden.nueva(
            USUARIO_ID,
            "AAPL",
            ActorOrden.USUARIO,
            USUARIO_ID.toString(),
            "Creación de la orden.",
            AHORA);
    when(ordenes.findById(orden.getId())).thenReturn(Optional.of(orden));

    assertThatThrownBy(
            () ->
                servicio.cambiarEstado(
                    orden.getId(),
                    EstadoOrden.EJECUTADA,
                    ActorOrden.SISTEMA,
                    "ms04",
                    "Intento inválido."))
        .isInstanceOf(TransicionInvalidaException.class);
    assertThat(orden.getEstado()).isEqualTo(EstadoOrden.PENDIENTE);
    verify(ordenes, never()).save(any());
    verify(outbox, never()).save(any());
  }

  @Test
  void cancelarAntesDeAceptacionRegistraTransicionYEvento() {
    Orden orden =
        Orden.nueva(
            USUARIO_ID,
            "AAPL",
            ActorOrden.USUARIO,
            USUARIO_ID.toString(),
            "Creación de la orden.",
            AHORA);
    orden.cambiarEstado(EstadoOrden.ENVIADA, ActorOrden.SISTEMA, "ms04", "Envío.", AHORA);
    when(ordenes.findById(orden.getId())).thenReturn(Optional.of(orden));

    servicio.cancelarAntesDeAceptacion(
        orden.getId(),
        ActorOrden.USUARIO,
        USUARIO_ID.toString(),
        "Cancelación antes de aceptación.");

    assertThat(orden.getEstado()).isEqualTo(EstadoOrden.CANCELADA);
    verify(ordenes).save(orden);
    verify(outbox).save(any(EventoOutbox.class));
  }

  @Test
  void cancelarRemanenteRegistraTransicionYEvento() {
    Orden orden =
        Orden.nueva(
            USUARIO_ID,
            "AAPL",
            ActorOrden.USUARIO,
            USUARIO_ID.toString(),
            "Creación de la orden.",
            AHORA);
    orden.cambiarEstado(EstadoOrden.ENVIADA, ActorOrden.SISTEMA, "ms04", "Envío.", AHORA);
    orden.cambiarEstado(
        EstadoOrden.EN_EJECUCION, ActorOrden.MS05, "ms05", "Orden aceptada.", AHORA);
    when(ordenes.findById(orden.getId())).thenReturn(Optional.of(orden));

    servicio.cancelarRemanente(
        orden.getId(), ActorOrden.USUARIO, USUARIO_ID.toString(), "Cancelación del remanente.");

    assertThat(orden.getEstado()).isEqualTo(EstadoOrden.CANCELADA);
    verify(ordenes).save(orden);
    verify(outbox).save(any(EventoOutbox.class));
  }

  @Test
  void historialDevuelveLaLineaDeTiempoYFallaSiLaOrdenNoExiste() {
    Orden orden =
        Orden.nueva(
            USUARIO_ID,
            "AAPL",
            ActorOrden.USUARIO,
            USUARIO_ID.toString(),
            "Creación de la orden.",
            AHORA);
    when(ordenes.findById(orden.getId())).thenReturn(Optional.of(orden));

    assertThat(servicio.historial(orden.getId())).hasSize(1);

    UUID inexistente = UUID.randomUUID();
    when(ordenes.findById(inexistente)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> servicio.historial(inexistente))
        .isInstanceOf(OrdenNoEncontradaException.class);
  }
}
