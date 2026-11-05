package co.edu.udistrital.accionesud.ordenes.clientes;

import java.time.Instant;
import java.util.Optional;

/** Catálogo y horario de ms02. */
public interface Mercados {

    /** La acción del catálogo, o vacío si ms02 no la conoce. */
    Optional<Accion> accion(String ticker);

    EstadoMercado estado(String mercadoCodigo);

    /** Acción del catálogo de ms02. */
    record Accion(String ticker, String empresa, String mercadoCodigo, boolean habilitada) {
    }

    /** Abierto o cerrado y, si está cerrado, cuándo abre. */
    record EstadoMercado(boolean abierto, Instant proximaApertura) {
    }
}
