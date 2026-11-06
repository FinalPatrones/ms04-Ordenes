package co.edu.udistrital.accionesud.ordenes.integracion;

public class CotizacionNoDisponibleException extends RuntimeException {

  public CotizacionNoDisponibleException(String mensaje, Throwable causa) {
    super(mensaje, causa);
  }

  public CotizacionNoDisponibleException(String mensaje) {
    super(mensaje);
  }
}
