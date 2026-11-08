package co.edu.udistrital.accionesud.ordenes.servicio;

import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Limpieza de medianoche: las órdenes en cola cuyo plazo de días hábiles terminó pasan a
 * EXPIRADA y se les devuelve lo apartado. Si ms04 estaba caído a medianoche, la siguiente
 * ejecución las recoge (la consulta es "vencidas hasta ahora").
 */
@Component
@ConditionalOnProperty(name = "ms04.saga.programada", havingValue = "true", matchIfMissing = true)
public class VencimientoProgramado {

    private static final Logger LOG = LoggerFactory.getLogger(VencimientoProgramado.class);

    private final OrdenServicio ordenes;
    private final Clock reloj;

    public VencimientoProgramado(OrdenServicio ordenes, Clock reloj) {
        this.ordenes = ordenes;
        this.reloj = reloj;
    }

    @Scheduled(cron = "${ms04.vencimiento.cron:0 0 0 * * *}", zone = "${ms04.vencimiento.zona:America/New_York}")
    public void limpiar() {
        int expiradas = ordenes.expirarVencidas(reloj.instant());
        if (expiradas > 0) {
            LOG.info("Vencimiento de medianoche: {} órdenes en cola pasaron a EXPIRADA", expiradas);
        }
    }
}
