package co.edu.udistrital.accionesud.ordenes.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OrdenTest {

  private static final Instant AHORA = Instant.parse("2026-11-03T12:00:00Z");
  private static final Instant DESPUES = AHORA.plusSeconds(60);
  private static final UUID USUARIO_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

  @Test
  void nacePendienteConSuHistorialInicial() {
    Orden orden = nueva();

    assertThat(orden.getEstado()).isEqualTo(EstadoOrden.PENDIENTE);
    assertThat(orden.getUsuarioId()).isEqualTo(USUARIO_ID);
    assertThat(orden.getTicker()).isEqualTo("AAPL");
    assertThat(orden.getCreadaEn()).isEqualTo(AHORA);
    assertThat(orden.getTransiciones())
        .singleElement()
        .satisfies(
            transicion -> {
              assertThat(transicion.getNumero()).isEqualTo(1);
              assertThat(transicion.getEstadoAnterior()).isNull();
              assertThat(transicion.getEstadoNuevo()).isEqualTo(EstadoOrden.PENDIENTE);
              assertThat(transicion.getActor()).isEqualTo(ActorOrden.USUARIO);
              assertThat(transicion.getActorId()).isEqualTo(USUARIO_ID.toString());
              assertThat(transicion.getMotivo()).isEqualTo("Creación de la orden.");
              assertThat(transicion.getOcurridaEn()).isEqualTo(AHORA);
            });
  }

  @Test
  void aplicaUnaTransicionValidaYConservaLaIdentidadDeLaOrden() {
    Orden orden = nueva();

    orden.cambiarEstado(
        EstadoOrden.FIRMADA_COMISIONISTA,
        ActorOrden.USUARIO,
        USUARIO_ID.toString(),
        "Firma de la orden.",
        DESPUES);

    assertThat(orden.getEstado()).isEqualTo(EstadoOrden.FIRMADA_COMISIONISTA);
    assertThat(orden.getUsuarioId()).isEqualTo(USUARIO_ID);
    assertThat(orden.getTicker()).isEqualTo("AAPL");
    assertThat(orden.getCreadaEn()).isEqualTo(AHORA);
    assertThat(orden.getActualizadaEn()).isEqualTo(DESPUES);
    assertThat(orden.getTransiciones()).hasSize(2);
    assertThat(orden.getTransiciones().get(0).getNumero()).isEqualTo(1);
    assertThat(orden.getTransiciones().get(1).getNumero()).isEqualTo(2);
    assertThat(orden.getTransiciones().get(1).getEstadoAnterior()).isEqualTo(EstadoOrden.PENDIENTE);
    assertThat(orden.getTransiciones().get(1).getEstadoNuevo())
        .isEqualTo(EstadoOrden.FIRMADA_COMISIONISTA);
  }

  @Test
  void registrarPendienteDesdeRevisionConservaElEstadoAnterior() {
    Orden orden = nueva();
    orden.cambiarEstado(EstadoOrden.EN_REVISION, ActorOrden.SISTEMA, "ms04", "Revisión.", DESPUES);

    orden.cambiarEstado(
        EstadoOrden.PENDIENTE,
        ActorOrden.SISTEMA,
        "ms04",
        "Revisión superada.",
        DESPUES.plusSeconds(60));

    TransicionEstado ultima = orden.getTransiciones().get(2);
    assertThat(ultima.getNumero()).isEqualTo(3);
    assertThat(ultima.getEstadoAnterior()).isEqualTo(EstadoOrden.EN_REVISION);
    assertThat(ultima.getEstadoNuevo()).isEqualTo(EstadoOrden.PENDIENTE);
  }

  @Test
  void rechazaUnaTransicionInvalidaSinCambiarLaOrden() {
    Orden orden = nueva();

    assertThatThrownBy(
            () ->
                orden.cambiarEstado(
                    EstadoOrden.EJECUTADA,
                    ActorOrden.SISTEMA,
                    "ms04",
                    "Intento inválido.",
                    DESPUES))
        .isInstanceOf(TransicionInvalidaException.class)
        .hasMessageContaining("PENDIENTE")
        .hasMessageContaining("EJECUTADA");
    assertThat(orden.getEstado()).isEqualTo(EstadoOrden.PENDIENTE);
    assertThat(orden.getTransiciones()).hasSize(1);
    assertThat(orden.getActualizadaEn()).isEqualTo(AHORA);
  }

  @Test
  void cancelarEnEjecucionNoAlteraLosDatosDeLaOrden() {
    Orden orden = nueva();
    orden.cambiarEstado(EstadoOrden.ENVIADA, ActorOrden.SISTEMA, "ms04", "Envío.", DESPUES);
    orden.cambiarEstado(
        EstadoOrden.EN_EJECUCION, ActorOrden.MS06, "ms06", "Ejecución.", DESPUES.plusSeconds(60));

    orden.cambiarEstado(
        EstadoOrden.CANCELADA,
        ActorOrden.USUARIO,
        USUARIO_ID.toString(),
        "Cancelación del remanente.",
        DESPUES.plusSeconds(120),
        ContextoTransicionOrden.cancelacionDeRemanente());

    assertThat(orden.getEstado()).isEqualTo(EstadoOrden.CANCELADA);
    assertThat(orden.getUsuarioId()).isEqualTo(USUARIO_ID);
    assertThat(orden.getTicker()).isEqualTo("AAPL");
    assertThat(orden.getCreadaEn()).isEqualTo(AHORA);
    assertThat(orden.getTransiciones()).hasSize(4);
  }

  @Test
  void noCancelaUnaOrdenEnviadaDespuesDeLaAceptacionDelBroker() {
    Orden orden = nueva();
    orden.cambiarEstado(EstadoOrden.ENVIADA, ActorOrden.SISTEMA, "ms04", "Envío.", DESPUES);

    assertThatThrownBy(
            () ->
                orden.cambiarEstado(
                    EstadoOrden.CANCELADA,
                    ActorOrden.USUARIO,
                    USUARIO_ID.toString(),
                    "Cancelación tardía.",
                    DESPUES.plusSeconds(60),
                    ContextoTransicionOrden.cancelacionDeRemanente()))
        .isInstanceOf(TransicionInvalidaException.class)
        .hasMessageContaining("aceptación del broker");
  }

  @Test
  void noCancelaUnaOrdenEnviadaSinVerificarElBroker() {
    Orden orden = nueva();
    orden.cambiarEstado(EstadoOrden.ENVIADA, ActorOrden.SISTEMA, "ms04", "Envío.", DESPUES);

    assertThatThrownBy(
            () ->
                orden.cambiarEstado(
                    EstadoOrden.CANCELADA,
                    ActorOrden.USUARIO,
                    USUARIO_ID.toString(),
                    "Cancelación.",
                    DESPUES.plusSeconds(60)))
        .isInstanceOf(TransicionInvalidaException.class)
        .hasMessageContaining("verificar el estado del broker");
  }

  @Test
  void exigeConservarElRemanenteAlCancelarEnEjecucion() {
    Orden orden = nueva();
    orden.cambiarEstado(EstadoOrden.ENVIADA, ActorOrden.SISTEMA, "ms04", "Envío.", DESPUES);
    orden.cambiarEstado(
        EstadoOrden.EN_EJECUCION,
        ActorOrden.MS05,
        "ms05",
        "Orden aceptada.",
        DESPUES.plusSeconds(60));

    assertThatThrownBy(
            () ->
                orden.cambiarEstado(
                    EstadoOrden.CANCELADA,
                    ActorOrden.USUARIO,
                    USUARIO_ID.toString(),
                    "Cancelación.",
                    DESPUES.plusSeconds(120)))
        .isInstanceOf(TransicionInvalidaException.class)
        .hasMessageContaining("remanente");
  }

  @Test
  void unEstadoFinalNoAceptaMasTransiciones() {
    Orden orden = nueva();
    orden.cambiarEstado(
        EstadoOrden.CANCELADA, ActorOrden.USUARIO, USUARIO_ID.toString(), "Cancelación.", DESPUES);

    assertThatThrownBy(
            () ->
                orden.cambiarEstado(
                    EstadoOrden.PENDIENTE,
                    ActorOrden.USUARIO,
                    USUARIO_ID.toString(),
                    "Reapertura.",
                    DESPUES.plusSeconds(60)))
        .isInstanceOf(TransicionInvalidaException.class);
  }

  private static Orden nueva() {
    return Orden.nueva(
        USUARIO_ID,
        "AAPL",
        ActorOrden.USUARIO,
        USUARIO_ID.toString(),
        "Creación de la orden.",
        AHORA);
  }
}
