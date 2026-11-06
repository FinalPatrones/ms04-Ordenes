package co.edu.udistrital.accionesud.ordenes.eventos;

import co.edu.udistrital.accionesud.ordenes.dominio.EventoOutbox;
import co.edu.udistrital.accionesud.ordenes.repositorio.OutboxRepositorio;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Date;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@ConditionalOnProperty(name = "ms04.outbox.habilitado", havingValue = "true", matchIfMissing = true)
public class PublicadorOutbox {

    public static final String EXCHANGE = "acciones.eventos";

    private static final Logger LOG = LoggerFactory.getLogger(PublicadorOutbox.class);

    private final OutboxRepositorio outbox;
    private final RabbitTemplate rabbit;
    private final TransactionTemplate transaccion;
    private final PropiedadesOutbox propiedades;
    private final Clock reloj;

    public PublicadorOutbox(OutboxRepositorio outbox, RabbitTemplate rabbit,
            PlatformTransactionManager transacciones, PropiedadesOutbox propiedades, Clock reloj) {
        this.outbox = outbox;
        this.rabbit = rabbit;
        this.transaccion = new TransactionTemplate(transacciones);
        this.propiedades = propiedades;
        this.reloj = reloj;
    }

    @Scheduled(fixedDelayString = "${ms04.outbox.intervalo:1s}")
    public void publicarPendientes() {
        try {
            Integer publicados = transaccion.execute(estado -> publicarLote());
            if (publicados != null && publicados > 0) {
                LOG.info("Outbox: {} eventos publicados en inf02", publicados);
            }
        } catch (AmqpException e) {
            LOG.warn("Outbox: inf02 no confirmó el lote; se reintenta en la siguiente vuelta: {}", e.getMessage());
        }
    }

    private int publicarLote() {
        List<EventoOutbox> pendientes = outbox.tomarPendientes(propiedades.lote());
        if (pendientes.isEmpty()) {
            return 0;
        }
        rabbit.invoke(operaciones -> {
            for (EventoOutbox evento : pendientes) {
                operaciones.send(EXCHANGE, evento.getTipoEvento(), mensaje(evento));
            }
            operaciones.waitForConfirmsOrDie(propiedades.esperaConfirmacion().toMillis());
            return null;
        });
        outbox.marcarPublicados(pendientes.stream().map(EventoOutbox::getId).toList(), reloj.instant());
        return pendientes.size();
    }

    static Message mensaje(EventoOutbox evento) {
        MessageProperties propiedades = new MessageProperties();
        propiedades.setMessageId(evento.getId().toString());
        propiedades.setType(evento.getTipoEvento());
        propiedades.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        propiedades.setContentEncoding(StandardCharsets.UTF_8.name());
        propiedades.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        propiedades.setTimestamp(Date.from(evento.getCreadoEn()));
        propiedades.setAppId(FabricaEventos.PRODUCTOR);
        // Saga: correlation_id = ordenId (contratos de eventos §1.1).
        propiedades.setCorrelationId(evento.getAgregadoId().toString());
        return new Message(evento.getPayload().getBytes(StandardCharsets.UTF_8), propiedades);
    }
}
