package co.edu.udistrital.accionesud.ordenes.orden.validacion;

import co.edu.udistrital.accionesud.ordenes.dominio.RechazoOrdenException;
import java.util.Optional;

public final class ReglaLimiteDiario implements ReglaValidacionOrden {

    @Override
    public Optional<MotivoRechazo> validar(ContextoOrden contexto) {
        if (!contexto.limiteDiarioPermitido()) {
            return Optional.of(new MotivoRechazo(RechazoOrdenException.SIN_PERMISO,
                "La orden supera el límite diario autorizado."));
        }
        return Optional.empty();
    }
}
