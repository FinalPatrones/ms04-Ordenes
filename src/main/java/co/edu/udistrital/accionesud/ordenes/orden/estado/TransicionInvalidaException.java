package co.edu.udistrital.accionesud.ordenes.orden.estado;

/** Compatible con los consumidores de la excepción de dominio existente. */
public class TransicionInvalidaException
        extends co.edu.udistrital.accionesud.ordenes.dominio.TransicionInvalidaException {

    private static final long serialVersionUID = 1L;

    public TransicionInvalidaException(co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden actual,
            co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden siguiente) {
        super(actual, siguiente);
    }

    public TransicionInvalidaException(String mensaje) {
        super(mensaje);
    }
}
