package co.edu.udistrital.accionesud.ordenes.clientes;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import java.util.Set;

/** Catálogo y horario de ms02. */
public interface Mercados {

    /** La acción del catálogo, o vacío si ms02 no la conoce. */
    Optional<Accion> accion(String ticker);

    EstadoMercado estado(String mercadoCodigo);

    /** {@code GET /mercados/{codigo}/calendario}: zona horaria y días de cierre (feriados). */
    Calendario calendario(String mercadoCodigo);

    /** Acción del catálogo de ms02. */
    record Accion(String ticker, String empresa, String mercadoCodigo, boolean habilitada) {
    }

    /** Abierto o cerrado y, si está cerrado, cuándo abre. */
    record EstadoMercado(boolean abierto, Instant proximaApertura) {
    }

    /** Zona del mercado y fechas en las que no abre. */
    record Calendario(ZoneId zona, Set<LocalDate> feriados) {
    }
}
