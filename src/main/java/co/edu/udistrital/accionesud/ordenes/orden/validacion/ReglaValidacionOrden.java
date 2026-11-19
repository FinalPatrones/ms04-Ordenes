package co.edu.udistrital.accionesud.ordenes.orden.validacion;

import java.util.Optional;

@FunctionalInterface
public interface ReglaValidacionOrden {

    Optional<MotivoRechazo> validar(ContextoOrden contexto);
}
