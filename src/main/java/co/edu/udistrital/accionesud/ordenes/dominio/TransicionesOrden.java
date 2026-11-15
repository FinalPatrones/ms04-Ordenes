package co.edu.udistrital.accionesud.ordenes.dominio;

import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class TransicionesOrden {

    private static final Map<EstadoOrden, Set<EstadoOrden>> SIGUIENTES = Map.of(
        EstadoOrden.PENDIENTE, Set.of(
            EstadoOrden.FIRMADA_COMISIONISTA,
            EstadoOrden.ENVIADA,
            EstadoOrden.CANCELADA,
            EstadoOrden.RECHAZADA,
            EstadoOrden.EXPIRADA,
            EstadoOrden.EN_REVISION,
            EstadoOrden.DETENIDA
        ),
        // Firmada por el comisionista (AUD-214): sigue la misma saga de una PENDIENTE.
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

    private TransicionesOrden() {
    }

    public static boolean permite(EstadoOrden actual, EstadoOrden siguiente) {
        Objects.requireNonNull(actual, "actual");
        Objects.requireNonNull(siguiente, "siguiente");
        return SIGUIENTES.getOrDefault(actual, Set.of()).contains(siguiente);
    }

    public static Set<EstadoOrden> siguientes(EstadoOrden actual) {
        Objects.requireNonNull(actual, "actual");
        return SIGUIENTES.getOrDefault(actual, Set.of());
    }
}
