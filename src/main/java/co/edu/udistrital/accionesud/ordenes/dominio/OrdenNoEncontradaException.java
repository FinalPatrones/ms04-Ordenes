package co.edu.udistrital.accionesud.ordenes.dominio;

import java.util.UUID;

public class OrdenNoEncontradaException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public OrdenNoEncontradaException(UUID id) {
        super("No existe la orden " + id);
    }
}
