package co.edu.udistrital.accionesud.ordenes.orden.validacion;

import co.edu.udistrital.accionesud.ordenes.servicio.Previsualizacion;
import co.edu.udistrital.accionesud.ordenes.servicio.SolicitudOrden;

/** Resultados de las políticas externas y datos ya calculados, sin consultas ni efectos secundarios. */
public record ContextoOrden(SolicitudOrden solicitud, Previsualizacion previsualizacion,
        boolean usuarioNoRestringido, boolean limiteDiarioPermitido,
        boolean autorizacionDobleRequerida, boolean autorizacionDobleConcedida) {

    /**
     * La autorización del usuario ya se comprobó en la entrada HTTP.
     * El flujo actual no aplica límite diario ni doble autorización: no se inventan políticas nuevas.
     */
    public static ContextoOrden paraConfirmacion(SolicitudOrden solicitud, Previsualizacion previsualizacion) {
        return new ContextoOrden(solicitud, previsualizacion, true, true, false, false);
    }

    public static ContextoOrden paraUsuario(boolean habilitado) {
        return new ContextoOrden(null, null, habilitado, true, false, false);
    }
}
