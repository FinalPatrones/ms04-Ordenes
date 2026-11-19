package co.edu.udistrital.accionesud.ordenes.orden.estado;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import co.edu.udistrital.accionesud.ordenes.dominio.ActorOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.ContextoTransicionOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.Orden;
import co.edu.udistrital.accionesud.ordenes.dominio.TransicionesOrden;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EstadosOrdenTest {

    private static final Instant AHORA = Instant.parse("2026-11-18T14:00:00Z");
    private static final UUID USUARIO = UUID.fromString("11111111-1111-1111-1111-111111111111");

    private static final Map<EstadoOrden, Set<EstadoOrden>> ESPERADAS = Map.of(
        EstadoOrden.PENDIENTE, Set.of(
            EstadoOrden.FIRMADA_COMISIONISTA,
            EstadoOrden.ENVIADA,
            EstadoOrden.CANCELADA,
            EstadoOrden.RECHAZADA,
            EstadoOrden.EXPIRADA,
            EstadoOrden.EN_REVISION,
            EstadoOrden.DETENIDA
        ),
        EstadoOrden.FIRMADA_COMISIONISTA, Set.of(
            EstadoOrden.ENVIADA,
            EstadoOrden.CANCELADA,
            EstadoOrden.RECHAZADA,
            EstadoOrden.EXPIRADA,
            EstadoOrden.EN_REVISION,
            EstadoOrden.DETENIDA
        ),
        EstadoOrden.ENVIADA, Set.of(
            EstadoOrden.EN_EJECUCION,
            EstadoOrden.CANCELADA,
            EstadoOrden.RECHAZADA,
            EstadoOrden.FALLIDA
        ),
        EstadoOrden.EN_EJECUCION, Set.of(
            EstadoOrden.EJECUTADA,
            EstadoOrden.CANCELADA,
            EstadoOrden.FALLIDA
        ),
        EstadoOrden.EN_REVISION, Set.of(
            EstadoOrden.PENDIENTE,
            EstadoOrden.CANCELADA,
            EstadoOrden.EXPIRADA
        ),
        EstadoOrden.DETENIDA, Set.of(
            EstadoOrden.PENDIENTE,
            EstadoOrden.CANCELADA
        )
    );

    @Test
    void aplicaLasTransicionesValidasEInvalidasDeLosOnceEstados() {
        assertEquals(11, EstadoOrden.values().length);
        for (EstadoOrden origen : EstadoOrden.values()) {
            for (EstadoOrden destino : EstadoOrden.values()) {
                Orden orden = crearEn(origen);
                int cantidad = orden.getTransiciones().size();
                Instant actualizada = orden.getActualizadaEn();
                EventoOrden evento = evento(origen, destino);
                boolean permitida = ESPERADAS.getOrDefault(origen, Set.of()).contains(destino);
                assertEquals(permitida, TransicionesOrden.permite(origen, destino));
                if (permitida) {
                    HistorialTransicion historial = orden.aplicar(evento);
                    assertEquals(destino, orden.getEstado());
                    assertEquals(cantidad + 1, orden.getTransiciones().size());
                    assertEquals(evento.actor(), historial.getActor());
                    assertEquals(evento.actorId(), historial.getActorId());
                    assertEquals(evento.hora(), historial.getOcurridaEn());
                    assertEquals(evento.motivo(), historial.getMotivo());
                    assertEquals(evento.hora(), orden.getActualizadaEn());
                    assertSame(historial, orden.getTransiciones().get(cantidad));
                } else {
                    assertThrows(TransicionInvalidaException.class, () -> orden.aplicar(evento),
                        origen + " -> " + destino);
                    assertEquals(origen, orden.getEstado());
                    assertEquals(cantidad, orden.getTransiciones().size());
                    assertEquals(actualizada, orden.getActualizadaEn());
                }
            }
        }
    }

    @Test
    void resuelveLosValoresPersistidosYLosFinalesNoTienenSalidas() {
        for (EstadoOrden estado : EstadoOrden.values()) {
            var comportamiento = RegistroEstados.obtener(estado);
            assertSame(comportamiento, RegistroEstados.obtener(estado.name()));
            assertEquals(estado, comportamiento.nombre());
            if (estado.esFinal()) {
                assertTrue(comportamiento.permitidas().isEmpty());
            } else {
                assertFalse(comportamiento.permitidas().isEmpty());
            }
            assertThrows(UnsupportedOperationException.class,
                () -> comportamiento.permitidas().add(EstadoOrden.PENDIENTE));
        }
        assertThrows(IllegalArgumentException.class, () -> RegistroEstados.obtener("DESCONOCIDA"));
    }

    @Test
    void conservaLasCondicionesEspecialesDeCancelacion() {
        Orden enviada = crearEn(EstadoOrden.ENVIADA);
        EventoOrden sinVerificar = new EventoOrden(EstadoOrden.CANCELADA, ActorOrden.USUARIO,
            USUARIO.toString(), "Cancelar.", AHORA);
        assertThrows(TransicionInvalidaException.class, () -> enviada.aplicar(sinVerificar));
        assertThrows(TransicionInvalidaException.class, () -> enviada.aplicar(new EventoOrden(
            EstadoOrden.CANCELADA, ActorOrden.USUARIO, USUARIO.toString(), "Cancelar.", AHORA,
            ContextoTransicionOrden.cancelacionDeRemanente())));
        Orden enEjecucion = crearEn(EstadoOrden.EN_EJECUCION);
        assertThrows(TransicionInvalidaException.class, () -> enEjecucion.aplicar(sinVerificar));
        assertEquals(EstadoOrden.ENVIADA, enviada.getEstado());
        assertEquals(EstadoOrden.EN_EJECUCION, enEjecucion.getEstado());
        assertInstanceOf(HistorialTransicion.class, enviada.getTransiciones().get(0));
    }

    private static EventoOrden evento(EstadoOrden origen, EstadoOrden destino) {
        ContextoTransicionOrden contexto = origen == EstadoOrden.EN_EJECUCION
            ? ContextoTransicionOrden.cancelacionDeRemanente()
            : ContextoTransicionOrden.cancelacionDeOrdenEnviada();
        return new EventoOrden(destino, ActorOrden.SISTEMA, "ms04", "Transición solicitada.",
            AHORA.plusSeconds(60), contexto);
    }

    private static Orden crearEn(EstadoOrden estado) {
        Orden orden = Orden.nueva(USUARIO, "AAPL", ActorOrden.USUARIO, USUARIO.toString(), "Creación.", AHORA);
        switch (estado) {
            case PENDIENTE -> {
                // La orden ya nace en este estado.
            }
            case EN_EJECUCION, EJECUTADA, FALLIDA -> {
                orden.aplicar(evento(orden.getEstado(), EstadoOrden.ENVIADA));
                if (estado == EstadoOrden.EJECUTADA) {
                    orden.aplicar(evento(orden.getEstado(), EstadoOrden.EN_EJECUCION));
                }
                orden.aplicar(evento(orden.getEstado(), estado));
            }
            default -> orden.aplicar(evento(orden.getEstado(), estado));
        }
        return orden;
    }
}
