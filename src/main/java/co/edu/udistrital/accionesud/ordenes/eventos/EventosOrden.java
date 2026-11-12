package co.edu.udistrital.accionesud.ordenes.eventos;

import co.edu.udistrital.accionesud.ordenes.dominio.Orden;
import co.edu.udistrital.accionesud.ordenes.repositorio.OutboxRepositorio;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Eventos E08 {@code OrdenCreada}, E09 {@code OrdenLista} y E11 {@code OrdenCancelada}
 * (contratos de eventos, sección Trading), escritos en el outbox de la transacción.
 */
@Component
public class EventosOrden {

    public static final String ORDEN_CREADA = "OrdenCreada";
    public static final String ORDEN_LISTA = "OrdenLista";
    public static final String ORDEN_CANCELADA = "OrdenCancelada";

    private final OutboxRepositorio outbox;
    private final FabricaEventos fabrica;

    public EventosOrden(OutboxRepositorio outbox, FabricaEventos fabrica) {
        this.outbox = outbox;
        this.fabrica = fabrica;
    }

    public void creada(Orden o, boolean encolada, Instant ahora) {
        Map<String, Object> datos = comunes(o);
        datos.put("vigencia", o.getVigencia().name());
        datos.put("expiraEn", null);
        datos.put("precioLimite", texto(o.getPrecioLimite()));
        datos.put("precioStop", texto(o.getPrecioStop()));
        datos.put("montoEstimado", texto(o.getMontoEstimado()));
        datos.put("comisionEstimada", texto(o.getComisionEstimada()));
        datos.put("encolada", encolada);
        datos.put("requiereFirma", false);
        outbox.save(fabrica.nuevo(ORDEN_CREADA, "Orden", o.getId(), datos, ahora));
    }

    public void lista(Orden o, Instant ahora) {
        Map<String, Object> datos = comunes(o);
        datos.put("vigencia", o.getVigencia().name());
        datos.put("expiraEn", null);
        datos.put("precioLimite", texto(o.getPrecioLimite()));
        datos.put("precioStop", texto(o.getPrecioStop()));
        datos.put("reservaId", o.getReservaId().toString());
        datos.put("clientOrderId", o.getId().toString());
        outbox.save(fabrica.nuevo(ORDEN_LISTA, "Orden", o.getId(), datos, ahora));
    }

    public void cancelada(Orden o, String motivo, BigDecimal cantidadEjecutada, Instant ahora) {
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("ordenId", o.getId().toString());
        datos.put("usuarioId", o.getUsuarioId().toString());
        datos.put("ticker", o.getTicker());
        datos.put("lado", o.getLado().name());
        datos.put("reservaId", o.getReservaId() == null ? null : o.getReservaId().toString());
        datos.put("cantidadEjecutada", cantidadEjecutada.stripTrailingZeros().toPlainString());
        datos.put("cantidadPendiente", o.getCantidad().subtract(cantidadEjecutada).max(BigDecimal.ZERO)
            .stripTrailingZeros().toPlainString());
        datos.put("motivo", motivo);
        outbox.save(fabrica.nuevo(ORDEN_CANCELADA, "Orden", o.getId(), datos, ahora));
    }

    private static Map<String, Object> comunes(Orden o) {
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("ordenId", o.getId().toString());
        datos.put("usuarioId", o.getUsuarioId().toString());
        datos.put("comisionistaId", o.getComisionistaId() == null ? null : o.getComisionistaId().toString());
        datos.put("mercadoCodigo", o.getMercadoCodigo());
        datos.put("ticker", o.getTicker());
        datos.put("lado", o.getLado().name());
        datos.put("tipoOrden", o.getTipo().name());
        datos.put("cantidad", o.getCantidad().stripTrailingZeros().toPlainString());
        datos.put("moneda", "USD");
        return datos;
    }

    private static String texto(BigDecimal valor) {
        return valor == null ? null : valor.toPlainString();
    }
}
