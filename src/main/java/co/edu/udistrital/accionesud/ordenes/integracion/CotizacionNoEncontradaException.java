package co.edu.udistrital.accionesud.ordenes.integracion;

public class CotizacionNoEncontradaException extends RuntimeException {

  public CotizacionNoEncontradaException(String ticker) {
    super("No existe cotización disponible para " + ticker);
  }
}
