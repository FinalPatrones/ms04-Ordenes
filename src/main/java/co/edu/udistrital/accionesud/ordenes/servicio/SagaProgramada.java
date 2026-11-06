package co.edu.udistrital.accionesud.ordenes.servicio;

import co.edu.udistrital.accionesud.ordenes.clientes.Mercados;
import co.edu.udistrital.accionesud.ordenes.clientes.Mercados.EstadoMercado;
import co.edu.udistrital.accionesud.ordenes.repositorio.SagaRepositorio;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Cada pocos segundos: libera las órdenes en cola cuyo mercado ya abrió (consulta ms02;
 * {@code MercadoAbierto} lo adelanta) y reintenta las reservas que fallaron por ms06.
 */
@Component
@ConditionalOnProperty(name = "ms04.saga.programada", havingValue = "true", matchIfMissing = true)
public class SagaProgramada {

    private static final Logger LOG = LoggerFactory.getLogger(SagaProgramada.class);
    private static final Duration ESPERA_REINTENTO = Duration.ofSeconds(10);

    private final SagaRepositorio saga;
    private final OrdenServicio ordenes;
    private final Mercados mercados;
    private final Clock reloj;

    public SagaProgramada(SagaRepositorio saga, OrdenServicio ordenes, Mercados mercados, Clock reloj) {
        this.saga = saga;
        this.ordenes = ordenes;
        this.mercados = mercados;
        this.reloj = reloj;
    }

    @Scheduled(fixedDelayString = "${ms04.saga.intervalo:5s}")
    public void ejecutar() {
        Instant ahora = reloj.instant();
        for (String[] encolada : saga.encoladasListas(ahora)) {
            liberar(UUID.fromString(encolada[0]), encolada[1], ahora);
        }
        for (UUID orden : saga.reservasPorReintentar(ahora.minus(ESPERA_REINTENTO))) {
            ejecutarSinFallar(orden);
        }
    }

    private void liberar(UUID orden, String mercado, Instant ahora) {
        try {
            EstadoMercado estado = mercados.estado(mercado);
            if (!estado.abierto()) {
                Instant siguiente = estado.proximaApertura() == null || estado.proximaApertura().isBefore(ahora)
                    ? ahora.plus(Duration.ofMinutes(5)) : estado.proximaApertura();
                saga.reprogramar(orden, siguiente);
                return;
            }
        } catch (RuntimeException e) {
            LOG.warn("No se pudo consultar el estado de {} en ms02: {}", mercado, e.getMessage());
            return;
        }
        saga.liberar(orden, ahora);
        LOG.info("Orden {} liberada de la cola: {} abrió", orden, mercado);
        ejecutarSinFallar(orden);
    }

    private void ejecutarSinFallar(UUID orden) {
        try {
            ordenes.avanzar(orden);
        } catch (RuntimeException e) {
            LOG.error("La saga de la orden {} falló; se reintenta en la siguiente vuelta", orden, e);
        }
    }
}
