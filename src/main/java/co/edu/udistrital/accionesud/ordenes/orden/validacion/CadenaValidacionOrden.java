package co.edu.udistrital.accionesud.ordenes.orden.validacion;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Ejecuta las reglas en el orden declarado y devuelve únicamente el primer rechazo. */
public final class CadenaValidacionOrden implements ReglaValidacionOrden {

    private final List<ReglaValidacionOrden> reglas;

    public CadenaValidacionOrden() {
        this(List.of(new ReglaMercadoAbierto(), new ReglaUsuarioNoRestringido(), new ReglaLimiteDiario(),
            new ReglaFondosSuficientes(), new ReglaAutorizacionDoble()));
    }

    public CadenaValidacionOrden(List<ReglaValidacionOrden> reglas) {
        this.reglas = List.copyOf(reglas);
    }

    /** Conserva la prioridad histórica de los rechazos al confirmar una orden. */
    public static CadenaValidacionOrden paraConfirmacion() {
        return new CadenaValidacionOrden(List.of(new ReglaFondosSuficientes(), new ReglaMercadoAbierto(),
            new ReglaUsuarioNoRestringido(), new ReglaLimiteDiario(), new ReglaAutorizacionDoble()));
    }

    @Override
    public Optional<MotivoRechazo> validar(ContextoOrden contexto) {
        Objects.requireNonNull(contexto, "contexto");
        for (ReglaValidacionOrden regla : reglas) {
            Optional<MotivoRechazo> rechazo = regla.validar(contexto);
            if (rechazo.isPresent()) {
                return rechazo;
            }
        }
        return Optional.empty();
    }
}
