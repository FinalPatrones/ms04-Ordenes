package co.edu.udistrital.accionesud.ordenes.orden.validacion;

import co.edu.udistrital.accionesud.ordenes.dominio.LadoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.RechazoOrdenException;
import co.edu.udistrital.accionesud.ordenes.servicio.Previsualizacion;
import java.util.Optional;

public final class ReglaFondosSuficientes implements ReglaValidacionOrden {

    @Override
    public Optional<MotivoRechazo> validar(ContextoOrden contexto) {
        Previsualizacion p = contexto.previsualizacion();
        if (p.suficiente()) {
            return Optional.empty();
        }
        return Optional.of(contexto.solicitud().lado() == LadoOrden.COMPRA
            ? new MotivoRechazo(RechazoOrdenException.FONDOS_INSUFICIENTES,
                "Saldo disponible insuficiente: USD " + p.disponible() + ", se necesitan USD " + p.montoAReservar())
            : new MotivoRechazo(RechazoOrdenException.ACCIONES_INSUFICIENTES,
                "Acciones disponibles insuficientes: tiene " + p.disponible().stripTrailingZeros().toPlainString()));
    }
}
