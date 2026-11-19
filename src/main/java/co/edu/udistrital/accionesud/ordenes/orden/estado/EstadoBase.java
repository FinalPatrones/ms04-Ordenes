package co.edu.udistrital.accionesud.ordenes.orden.estado;

import co.edu.udistrital.accionesud.ordenes.dominio.Orden;
import java.util.Objects;
import java.util.Set;

abstract class EstadoBase implements EstadoOrden {

    private final co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden nombre;
    private final Set<co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden> permitidas;

    protected EstadoBase(co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden nombre,
            Set<co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden> permitidas) {
        this.nombre = nombre;
        this.permitidas = Set.copyOf(permitidas);
    }

    @Override
    public final co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden nombre() {
        return nombre;
    }

    @Override
    public final Set<co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden> permitidas() {
        return permitidas;
    }

    @Override
    public final EstadoOrden transicionar(Orden orden, EventoOrden evento) {
        Objects.requireNonNull(orden, "orden");
        Objects.requireNonNull(evento, "evento");
        Objects.requireNonNull(evento.destino(), "siguiente");
        if (!permitidas.contains(evento.destino())) {
            throw new TransicionInvalidaException(nombre, evento.destino());
        }
        Objects.requireNonNull(evento.contexto(), "contexto");
        validarCondiciones(evento);
        return RegistroEstados.obtener(evento.destino());
    }

    protected void validarCondiciones(EventoOrden evento) {
        // Los estados sin condiciones adicionales solo verifican sus salidas permitidas.
    }
}
