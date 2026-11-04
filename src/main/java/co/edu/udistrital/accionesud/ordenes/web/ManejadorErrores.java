package co.edu.udistrital.accionesud.ordenes.web;

import co.edu.udistrital.accionesud.ordenes.dominio.OrdenNoEncontradaException;
import co.edu.udistrital.accionesud.ordenes.dominio.TransicionInvalidaException;
import java.util.Map;
import org.springframework.http.HttpStatus;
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
}
