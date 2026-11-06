package co.edu.udistrital.accionesud.ordenes.integracion;

public class CotizacionInconsistenteException extends RuntimeException {

  public CotizacionInconsistenteException(String tickerSolicitado, String tickerRecibido) {
    super(
        "ms03 devolvió el ticker " + tickerRecibido + " para la solicitud de " + tickerSolicitado);
  }
}
