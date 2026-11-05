package co.edu.udistrital.accionesud.ordenes.web;

import co.edu.udistrital.accionesud.ordenes.clientes.ServicioNoDisponibleException;
import co.edu.udistrital.accionesud.ordenes.dominio.OrdenNoEncontradaException;
import co.edu.udistrital.accionesud.ordenes.dominio.RechazoOrdenException;
import co.edu.udistrital.accionesud.ordenes.dominio.TransicionInvalidaException;
import java.util.Map;
import java.util.TreeMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Errores en RFC 9457 (application/problem+json), como ms01 y ms06. Se conserva la
 * propiedad {@code mensaje} (= {@code detail}) que ya usaban los clientes del historial.
 */
@RestControllerAdvice
public class ManejadorErrores {

    private static final Logger LOG = LoggerFactory.getLogger(ManejadorErrores.class);

    private static ProblemDetail problema(HttpStatus estado, String detalle) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(estado, detalle);
        p.setProperty("mensaje", detalle);
        return p;
    }

    @ExceptionHandler(OrdenNoEncontradaException.class)
    ProblemDetail ordenNoEncontrada(OrdenNoEncontradaException e) {
        return problema(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(TransicionInvalidaException.class)
    ProblemDetail transicionInvalida(TransicionInvalidaException e) {
        return problema(HttpStatus.CONFLICT, e.getMessage());
    }

    /** 409 si falta saldo o acciones, o hay que confirmar el encolado; 422 datos; 403 permisos. */
    @ExceptionHandler(RechazoOrdenException.class)
    ProblemDetail rechazo(RechazoOrdenException e) {
        HttpStatus estado = switch (e.getCodigo()) {
            case RechazoOrdenException.DATOS_INVALIDOS, RechazoOrdenException.ACCION_NO_DISPONIBLE ->
                HttpStatus.UNPROCESSABLE_CONTENT;
            case RechazoOrdenException.SIN_PERMISO -> HttpStatus.FORBIDDEN;
            default -> HttpStatus.CONFLICT;
        };
        ProblemDetail p = problema(estado, e.getMessage());
        p.setProperty("codigo", e.getCodigo());
        return p;
    }

    @ExceptionHandler(ServicioNoDisponibleException.class)
    ProblemDetail noDisponible(ServicioNoDisponibleException e) {
        LOG.warn("Dependencia no disponible: {}", e.getMessage());
        return problema(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage());
    }

    @ExceptionHandler(SinUsuarioException.class)
    ProblemDetail sinUsuario(SinUsuarioException e) {
        return problema(HttpStatus.UNAUTHORIZED, e.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail datosInvalidos(MethodArgumentNotValidException e) {
        Map<String, String> errores = new TreeMap<>();
        for (FieldError campo : e.getBindingResult().getFieldErrors()) {
            errores.merge(campo.getField(), campo.getDefaultMessage(), (a, b) -> a + "; " + b);
        }
        ProblemDetail p = problema(HttpStatus.BAD_REQUEST, "Datos inválidos");
        p.setProperty("errores", errores);
        return p;
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    ProblemDetail ilegible(Exception e) {
        LOG.info("Petición inválida: {}", e.getMessage());
        return problema(HttpStatus.BAD_REQUEST, "Petición inválida");
    }
}
