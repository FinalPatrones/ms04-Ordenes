package co.edu.udistrital.accionesud.ordenes.orden.estado;

import co.edu.udistrital.accionesud.ordenes.dominio.Orden;
import java.util.Set;

/** Comportamiento del estado; el enum existente sigue siendo el valor persistido. */
public interface EstadoOrden {

    co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden nombre();

    EstadoOrden transicionar(Orden orden, EventoOrden evento);

    Set<co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden> permitidas();
}
