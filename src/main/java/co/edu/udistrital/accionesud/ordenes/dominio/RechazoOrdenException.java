package co.edu.udistrital.accionesud.ordenes.dominio;

import java.io.Serial;

/**
 * La orden no se puede crear o continuar por una regla de negocio. El {@code codigo} es
 * estable para el frontend: {@code FONDOS_INSUFICIENTES}, {@code ACCIONES_INSUFICIENTES},
 * {@code ACCION_NO_DISPONIBLE}, {@code CONFIRMAR_ENCOLADO}, {@code DATOS_INVALIDOS},
 * {@code SIN_PERMISO}, {@code NO_CANCELABLE}.
 */
public class RechazoOrdenException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    public static final String FONDOS_INSUFICIENTES = "FONDOS_INSUFICIENTES";
    public static final String ACCIONES_INSUFICIENTES = "ACCIONES_INSUFICIENTES";
    public static final String ACCION_NO_DISPONIBLE = "ACCION_NO_DISPONIBLE";
    public static final String CONFIRMAR_ENCOLADO = "CONFIRMAR_ENCOLADO";
    public static final String DATOS_INVALIDOS = "DATOS_INVALIDOS";
    public static final String SIN_PERMISO = "SIN_PERMISO";
    public static final String NO_CANCELABLE = "NO_CANCELABLE";
    /** Reconfirmar una orden que no está EN_REVISION (AUD-171). */
    public static final String NO_EN_REVISION = "NO_EN_REVISION";

    private final String codigo;

    public RechazoOrdenException(String codigo, String mensaje) {
        super(mensaje);
        this.codigo = codigo;
    }

    public RechazoOrdenException(String codigo, String mensaje, Throwable causa) {
        super(mensaje, causa);
        this.codigo = codigo;
    }

    public String getCodigo() {
        return codigo;
    }
}
