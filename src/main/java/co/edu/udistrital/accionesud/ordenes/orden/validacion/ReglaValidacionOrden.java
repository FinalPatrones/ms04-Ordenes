package co.edu.udistrital.accionesud.ordenes.orden.validacion;

import java.util.Optional;

public interface ReglaValidacionOrden {

    Optional<MotivoRechazo> validar(ContextoOrden contexto);
}
