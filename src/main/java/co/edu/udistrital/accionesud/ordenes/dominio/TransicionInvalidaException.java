package co.edu.udistrital.accionesud.ordenes.dominio;

public class TransicionInvalidaException extends RuntimeException {

    public TransicionInvalidaException(EstadoOrden actual, EstadoOrden siguiente) {
        super("No se puede pasar de " + actual + " a " + siguiente);
    }

    public TransicionInvalidaException(String mensaje) {
        super(mensaje);
    }
}
