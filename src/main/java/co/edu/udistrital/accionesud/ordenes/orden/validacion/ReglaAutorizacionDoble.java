package co.edu.udistrital.accionesud.ordenes.orden.validacion;

import co.edu.udistrital.accionesud.ordenes.dominio.RechazoOrdenException;
import java.util.Optional;

public final class ReglaAutorizacionDoble implements ReglaValidacionOrden {

    @Override
    public Optional<MotivoRechazo> validar(ContextoOrden contexto) {
        if (contexto.autorizacionDobleRequerida() && !contexto.autorizacionDobleConcedida()) {
            return Optional.of(new MotivoRechazo(RechazoOrdenException.SIN_PERMISO,
                "La orden requiere una segunda autorización."));
        }
        return Optional.empty();
    }
}
