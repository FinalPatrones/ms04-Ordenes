package co.edu.udistrital.accionesud.ordenes.orden.validacion;

import co.edu.udistrital.accionesud.ordenes.dominio.RechazoOrdenException;
import java.util.Optional;

public final class ReglaUsuarioNoRestringido implements ReglaValidacionOrden {

    @Override
    public Optional<MotivoRechazo> validar(ContextoOrden contexto) {
        if (!contexto.usuarioNoRestringido()) {
            return Optional.of(new MotivoRechazo(RechazoOrdenException.SIN_PERMISO,
                "El usuario no está habilitado para operar."));
        }
        return Optional.empty();
    }
}
