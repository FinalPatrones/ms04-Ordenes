package co.edu.udistrital.accionesud.ordenes.dominio;

import co.edu.udistrital.accionesud.ordenes.orden.estado.RegistroEstados;
import java.util.Objects;
import java.util.Set;

/** Fachada compatible para los consumidores de la matriz anterior. */
public final class TransicionesOrden {

    private TransicionesOrden() {
    }

    public static boolean permite(EstadoOrden actual, EstadoOrden siguiente) {
        Objects.requireNonNull(actual, "actual");
        Objects.requireNonNull(siguiente, "siguiente");
        return RegistroEstados.obtener(actual).permitidas().contains(siguiente);
    }

    public static Set<EstadoOrden> siguientes(EstadoOrden actual) {
        Objects.requireNonNull(actual, "actual");
        return RegistroEstados.obtener(actual).permitidas();
    }
}
