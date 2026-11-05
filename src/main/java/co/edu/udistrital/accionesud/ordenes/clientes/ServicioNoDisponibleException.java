package co.edu.udistrital.accionesud.ordenes.clientes;

import java.io.Serial;

/** ms02, ms03 o ms06 no respondieron o fallaron: la operación no se puede completar ahora (503). */
public class ServicioNoDisponibleException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    public ServicioNoDisponibleException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
