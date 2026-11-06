package co.edu.udistrital.accionesud.ordenes.web;

import co.edu.udistrital.accionesud.ordenes.dominio.OrdenNoEncontradaException;
import co.edu.udistrital.accionesud.ordenes.dominio.TransicionInvalidaException;
import co.edu.udistrital.accionesud.ordenes.integracion.CotizacionDesactualizadaException;
import co.edu.udistrital.accionesud.ordenes.integracion.CotizacionInconsistenteException;
import co.edu.udistrital.accionesud.ordenes.integracion.CotizacionNoDisponibleException;
import co.edu.udistrital.accionesud.ordenes.integracion.CotizacionNoEncontradaException;
import co.edu.udistrital.accionesud.ordenes.integracion.CotizacionSolicitudInvalidaException;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ManejadorErrores {

  @ExceptionHandler(OrdenNoEncontradaException.class)
  @ResponseStatus(HttpStatus.NOT_FOUND)
  public Map<String, String> ordenNoEncontrada(OrdenNoEncontradaException e) {
    return Map.of("mensaje", e.getMessage());
  }

  @ExceptionHandler(TransicionInvalidaException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  public Map<String, String> transicionInvalida(TransicionInvalidaException e) {
    return Map.of("mensaje", e.getMessage());
  }

  @ExceptionHandler({
    CotizacionNoEncontradaException.class,
    CotizacionDesactualizadaException.class
  })
  @ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
  public Map<String, String> cotizacionInvalida(RuntimeException e) {
    return Map.of("mensaje", e.getMessage());
  }

  @ExceptionHandler(CotizacionSolicitudInvalidaException.class)
  @ResponseStatus(HttpStatus.BAD_GATEWAY)
  public Map<String, String> solicitudCotizacionInvalida(CotizacionSolicitudInvalidaException e) {
    return Map.of("mensaje", e.getMessage());
  }

  @ExceptionHandler({CotizacionNoDisponibleException.class, CotizacionInconsistenteException.class})
  @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
  public Map<String, String> cotizacionNoDisponible(RuntimeException e) {
    return Map.of("mensaje", e.getMessage());
  }

  @ExceptionHandler({IllegalArgumentException.class, MethodArgumentNotValidException.class})
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  public Map<String, String> solicitudInvalida(Exception e) {
    return Map.of("mensaje", e.getMessage() == null ? "Solicitud inválida" : e.getMessage());
  }
}
