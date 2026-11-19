package co.edu.udistrital.accionesud.ordenes.orden.estado;

import java.util.Map;
import java.util.Objects;

/** Instancias sin datos de orden, compartidas y resueltas desde el valor guardado en BD. */
public final class RegistroEstados {

    private static final Map<co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden, EstadoOrden> ESTADOS =
        Map.ofEntries(
        Map.entry(co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden.PENDIENTE, new Pendiente()),
        Map.entry(co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden.FIRMADA_COMISIONISTA,
            new FirmadaPorComisionista()),
        Map.entry(co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden.ENVIADA, new Enviada()),
        Map.entry(co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden.EN_EJECUCION, new EnEjecucion()),
        Map.entry(co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden.EJECUTADA, new Ejecutada()),
        Map.entry(co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden.CANCELADA, new Cancelada()),
        Map.entry(co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden.RECHAZADA, new Rechazada()),
        Map.entry(co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden.EXPIRADA, new Expirada()),
        Map.entry(co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden.EN_REVISION, new EnRevision()),
        Map.entry(co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden.FALLIDA, new Fallida()),
        Map.entry(co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden.DETENIDA, new Detenida())
    );

    private RegistroEstados() {
    }

    public static EstadoOrden obtener(co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden estado) {
        return ESTADOS.get(Objects.requireNonNull(estado, "estado"));
    }

    public static EstadoOrden obtener(String valor) {
        return obtener(co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden.valueOf(valor));
    }
}
