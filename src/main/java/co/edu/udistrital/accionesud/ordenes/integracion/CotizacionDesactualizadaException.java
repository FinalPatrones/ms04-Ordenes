package co.edu.udistrital.accionesud.ordenes.integracion;

public class CotizacionDesactualizadaException extends RuntimeException {

  public CotizacionDesactualizadaException(String ticker) {
    super("La cotización de " + ticker + " está desactualizada");
  }
}
