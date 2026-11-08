package co.edu.udistrital.accionesud.ordenes.servicio;

import co.edu.udistrital.accionesud.ordenes.clientes.Mercados;
import co.edu.udistrital.accionesud.ordenes.clientes.Mercados.Calendario;
import co.edu.udistrital.accionesud.ordenes.dominio.Vencimiento;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Cuándo vence una orden que entra en cola: {@code ms04.vencimiento.dias-habiles} días hábiles
 * del mercado (calendario de ms02), a medianoche en su zona. Si ms02 no da el calendario, se
 * cuentan solo los fines de semana en la zona por defecto: la orden no se bloquea por eso.
 */
@Component
public class PlazoEncolado {

    private static final Logger LOG = LoggerFactory.getLogger(PlazoEncolado.class);

    private final Mercados mercados;
    private final int diasHabiles;
    private final ZoneId zonaPorDefecto;

    public PlazoEncolado(Mercados mercados, @Value("${ms04.vencimiento.dias-habiles:2}") int diasHabiles,
            @Value("${ms04.vencimiento.zona:America/New_York}") String zonaPorDefecto) {
        this.mercados = mercados;
        this.diasHabiles = diasHabiles;
        this.zonaPorDefecto = ZoneId.of(zonaPorDefecto);
    }

    public Instant expiraEn(String mercadoCodigo, Instant confirmada) {
        Calendario calendario = calendario(mercadoCodigo);
        return Vencimiento.calcular(confirmada, calendario.zona(), calendario.feriados(), diasHabiles);
    }

    private Calendario calendario(String mercadoCodigo) {
        try {
            Calendario calendario = mercados.calendario(mercadoCodigo);
            if (calendario != null) {
                return calendario;
            }
        } catch (RuntimeException e) {
            LOG.warn("Sin calendario de {} en ms02 ({}); el vencimiento solo descuenta fines de semana",
                mercadoCodigo, e.getMessage());
        }
        return new Calendario(zonaPorDefecto, Set.of());
    }
}
