package co.edu.udistrital.accionesud.ordenes.web;

import co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.LadoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.Orden;
import co.edu.udistrital.accionesud.ordenes.dominio.TipoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.TransicionEstado;
import co.edu.udistrital.accionesud.ordenes.repositorio.SagaRepositorio.Ejecutado;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Orden con lo ejecutado hasta ahora y el motivo de su último cambio de estado. */
public record OrdenDto(UUID id, String ticker, String mercadoCodigo, LadoOrden lado, TipoOrden tipo,
        String vigencia, BigDecimal cantidad, BigDecimal precioLimite, BigDecimal precioStop,
        EstadoOrden estado, String motivo,
        BigDecimal montoEstimado, BigDecimal comisionEstimada, BigDecimal cantidadEjecutada,
        BigDecimal precioPromedio, boolean encolada, Instant liberarEn, Instant expiraEn, Instant creadaEn,
        Instant actualizadaEn) {

    public static OrdenDto de(Orden o, Ejecutado ejecutado, Instant liberarEn) {
        List<TransicionEstado> transiciones = o.getTransiciones();
        String motivo = transiciones.isEmpty() ? null : transiciones.get(transiciones.size() - 1).getMotivo();
        return de(o, ejecutado, liberarEn, motivo);
    }

    public static OrdenDto de(Orden o, Ejecutado ejecutado, Instant liberarEn, String motivo) {
        return new OrdenDto(o.getId(), o.getTicker(), o.getMercadoCodigo(), o.getLado(), o.getTipo(),
            o.getVigencia() == null ? null : o.getVigencia().name(),
            o.getCantidad() == null ? null : o.getCantidad().stripTrailingZeros(), o.getPrecioLimite(),
            o.getPrecioStop(), o.getEstado(), motivo, o.getMontoEstimado(), o.getComisionEstimada(),
            ejecutado.cantidad().stripTrailingZeros(), ejecutado.precioPromedio(), liberarEn != null, liberarEn,
            o.getExpiraEn(), o.getCreadaEn(), o.getActualizadaEn());
    }
}
