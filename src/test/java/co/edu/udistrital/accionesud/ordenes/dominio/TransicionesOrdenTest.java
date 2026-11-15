package co.edu.udistrital.accionesud.ordenes.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class TransicionesOrdenTest {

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
    void coincideConLaMatrizDelDiseno() {
        for (EstadoOrden actual : EstadoOrden.values()) {
            for (EstadoOrden siguiente : EstadoOrden.values()) {
                boolean esperada = ESPERADAS.getOrDefault(actual, Set.of()).contains(siguiente);
                assertThat(TransicionesOrden.permite(actual, siguiente))
                    .as("%s -> %s", actual, siguiente)
                    .isEqualTo(esperada);
            }
        }
    }

    @Test
    void losEstadosFinalesNoTienenSalidas() {
        for (EstadoOrden estado : EstadoOrden.values()) {
            if (estado.esFinal()) {
                assertThat(TransicionesOrden.siguientes(estado)).isEmpty();
            }
        }
    }
}
