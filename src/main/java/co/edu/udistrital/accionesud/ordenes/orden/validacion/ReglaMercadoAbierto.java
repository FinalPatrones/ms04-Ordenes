package co.edu.udistrital.accionesud.ordenes.orden.validacion;

import co.edu.udistrital.accionesud.ordenes.dominio.RechazoOrdenException;
import co.edu.udistrital.accionesud.ordenes.servicio.Previsualizacion;
import java.util.Optional;

public final class ReglaMercadoAbierto implements ReglaValidacionOrden {

    @Override
    public Optional<MotivoRechazo> validar(ContextoOrden contexto) {
        Previsualizacion p = contexto.previsualizacion();
        if (!p.mercadoAbierto() && !contexto.solicitud().encoladoConfirmado()) {
            return Optional.of(new MotivoRechazo(RechazoOrdenException.CONFIRMAR_ENCOLADO,
                "El mercado " + p.mercadoCodigo() + " está cerrado. Confirme para dejar la orden en cola hasta "
                    + (p.proximaApertura() == null ? "la próxima apertura" : p.proximaApertura().toString())));
        }
        return Optional.empty();
    }
}
