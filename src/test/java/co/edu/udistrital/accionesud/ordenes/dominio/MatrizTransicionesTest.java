package co.edu.udistrital.accionesud.ordenes.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * AUD-221 · Las 121 combinaciones de los 11 estados contra la Tabla 5 de requerimientos,
 * escrita aquí de forma independiente de {@link TransicionesOrden}: cada transición
 * permitida se puede hacer y cada una no permitida se rechaza sin cambiar la orden.
 */
class MatrizTransicionesTest {

    private static final Instant AHORA = Instant.parse("2026-11-05T15:00:00Z");

    private static final Map<EstadoOrden, Set<EstadoOrden>> TABLA_5 = Map.of(
        EstadoOrden.PENDIENTE, EnumSet.of(EstadoOrden.FIRMADA_COMISIONISTA, EstadoOrden.ENVIADA,
            EstadoOrden.CANCELADA, EstadoOrden.RECHAZADA, EstadoOrden.EXPIRADA, EstadoOrden.EN_REVISION,
            EstadoOrden.DETENIDA),
        EstadoOrden.FIRMADA_COMISIONISTA, EnumSet.of(EstadoOrden.ENVIADA, EstadoOrden.CANCELADA,
            EstadoOrden.RECHAZADA, EstadoOrden.EXPIRADA, EstadoOrden.EN_REVISION, EstadoOrden.DETENIDA),
        EstadoOrden.ENVIADA, EnumSet.of(EstadoOrden.EN_EJECUCION, EstadoOrden.CANCELADA, EstadoOrden.RECHAZADA,
            EstadoOrden.FALLIDA),
        EstadoOrden.EN_EJECUCION, EnumSet.of(EstadoOrden.EJECUTADA, EstadoOrden.CANCELADA, EstadoOrden.FALLIDA),
        EstadoOrden.EN_REVISION, EnumSet.of(EstadoOrden.PENDIENTE, EstadoOrden.CANCELADA, EstadoOrden.EXPIRADA),
        EstadoOrden.DETENIDA, EnumSet.of(EstadoOrden.PENDIENTE, EstadoOrden.CANCELADA));

    private static final Set<EstadoOrden> FINALES = EnumSet.of(EstadoOrden.EJECUTADA, EstadoOrden.CANCELADA,
        EstadoOrden.RECHAZADA, EstadoOrden.EXPIRADA, EstadoOrden.FALLIDA);

    @Test
    void cadaParDeEstadosCoincideConLaTabla5() {
        int revisadas = 0;
        for (EstadoOrden origen : EstadoOrden.values()) {
            for (EstadoOrden destino : EstadoOrden.values()) {
                boolean esperado = TABLA_5.getOrDefault(origen, Set.of()).contains(destino);
                assertThat(TransicionesOrden.permite(origen, destino))
                    .as("%s → %s", origen, destino).isEqualTo(esperado);
                revisadas++;
            }
        }
        assertThat(revisadas).isEqualTo(121);
    }

    @Test
    void losEstadosFinalesNoTienenSalidaYLosDemasSi() {
        for (EstadoOrden e : EstadoOrden.values()) {
            assertThat(e.esFinal()).as(e.name()).isEqualTo(FINALES.contains(e));
            assertThat(TransicionesOrden.siguientes(e).isEmpty()).as(e.name()).isEqualTo(FINALES.contains(e));
        }
    }

    @Test
    void laOrdenAplicaLasPermitidasYRechazaLasDemasSinCambiar() {
        for (Map.Entry<EstadoOrden, Set<EstadoOrden>> fila : TABLA_5.entrySet()) {
            for (EstadoOrden destino : EstadoOrden.values()) {
                Orden orden = enEstado(fila.getKey());
                int antes = orden.getTransiciones().size();
                if (fila.getValue().contains(destino)) {
                    // Cancelar en ENVIADA exige verificar el broker antes de su aceptación; en
                    // EN_EJECUCION, conservar el remanente (reglas especiales de la orden).
                    ContextoTransicionOrden contexto = fila.getKey() == EstadoOrden.ENVIADA
                        ? ContextoTransicionOrden.antesDeAceptacionDelBroker()
                        : ContextoTransicionOrden.cancelacionDeRemanente();
                    orden.cambiarEstado(destino, ActorOrden.SISTEMA, "ms04", "prueba", AHORA, contexto);
                    assertThat(orden.getEstado()).isEqualTo(destino);
                    assertThat(orden.getTransiciones()).hasSize(antes + 1);
                } else {
                    assertThatThrownBy(() -> orden.cambiarEstado(destino, ActorOrden.SISTEMA, "ms04", "prueba",
                        AHORA)).isInstanceOf(TransicionInvalidaException.class);
                    assertThat(orden.getEstado()).isEqualTo(fila.getKey());
                    assertThat(orden.getTransiciones()).hasSize(antes);
                }
            }
        }
    }

    /** Una orden llevada al estado pedido por un camino válido de la tabla. */
   
/** Una orden llevada al estado pedido por un camino válido de la tabla. */
    private static Orden enEstado(EstadoOrden objetivo) {
        Orden o = Orden.crear(
            new DatosOrden(
                UUID.randomUUID(),
                "AAPL",
                "NASDAQ",
                LadoOrden.COMPRA,
                TipoOrden.MARKET,
                Vigencia.DIA,
                BigDecimal.ONE,
                null,
                null,
                BigDecimal.TEN,
                BigDecimal.ONE,
                null
            ),
            AHORA
        );

        EstadoOrden[] camino = switch (objetivo) {
            case PENDIENTE -> new EstadoOrden[] {};
            case FIRMADA_COMISIONISTA -> new EstadoOrden[] {
                EstadoOrden.FIRMADA_COMISIONISTA
            };
            case ENVIADA -> new EstadoOrden[] {
                EstadoOrden.ENVIADA
            };
            case EN_EJECUCION -> new EstadoOrden[] {
                EstadoOrden.ENVIADA,
                EstadoOrden.EN_EJECUCION
            };
            case EN_REVISION -> new EstadoOrden[] {
                EstadoOrden.EN_REVISION
            };
            case DETENIDA -> new EstadoOrden[] {
                EstadoOrden.DETENIDA
            };
            default -> throw new IllegalArgumentException(objetivo.name());
        };

        for (EstadoOrden paso : camino) {
            o.cambiarEstado(
                paso,
                ActorOrden.SISTEMA,
                "ms04",
                "preparar",
                AHORA
            );
        }

        return o;
    }
}

