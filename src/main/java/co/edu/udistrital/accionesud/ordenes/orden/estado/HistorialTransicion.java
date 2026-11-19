package co.edu.udistrital.accionesud.ordenes.orden.estado;

import co.edu.udistrital.accionesud.ordenes.dominio.ActorOrden;
import java.time.Instant;

/** Datos del historial que persiste la entidad TransicionEstado existente. */
public interface HistorialTransicion {

    ActorOrden getActor();

    String getActorId();

    Instant getOcurridaEn();

    String getMotivo();
}
