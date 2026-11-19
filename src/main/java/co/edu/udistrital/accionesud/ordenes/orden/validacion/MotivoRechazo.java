package co.edu.udistrital.accionesud.ordenes.orden.validacion;

import co.edu.udistrital.accionesud.ordenes.dominio.RechazoOrdenException;

/** Conserva el código y el mensaje de rechazo que reciben los consumidores actuales. */
public record MotivoRechazo(String codigo, String mensaje) {

    public RechazoOrdenException excepcion() {
        return new RechazoOrdenException(codigo, mensaje);
    }
}
