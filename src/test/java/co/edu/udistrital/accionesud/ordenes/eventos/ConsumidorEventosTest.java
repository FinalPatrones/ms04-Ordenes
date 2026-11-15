package co.edu.udistrital.accionesud.ordenes.eventos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import co.edu.udistrital.accionesud.ordenes.servicio.EjecucionesServicio;
import co.edu.udistrital.accionesud.ordenes.servicio.FirmasServicio;
import co.edu.udistrital.accionesud.ordenes.servicio.EjecucionesServicio.Resultado;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import tools.jackson.databind.json.JsonMapper;

class ConsumidorEventosTest {

    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void loQueNoCumpleElContratoVaALaDlq() {
        EjecucionesServicio ejecuciones = mock(EjecucionesServicio.class);
        ConsumidorEventos consumidor = new ConsumidorEventos(ejecuciones, mock(FirmasServicio.class), json);
        assertThatThrownBy(() -> consumidor.recibir(mensaje("{")))
            .isInstanceOf(AmqpRejectAndDontRequeueException.class);
        assertThatThrownBy(() -> consumidor.recibir(mensaje("{\"tipo\":\"OrdenEjecutada\"}")))
            .isInstanceOf(AmqpRejectAndDontRequeueException.class);

        when(ejecuciones.procesar(any())).thenReturn(Resultado.APLICADO);
        consumidor.recibir(mensaje("{\"eventId\":\"" + UUID.randomUUID() + "\",\"tipo\":\"OrdenRechazada\"}"));
        verify(ejecuciones).procesar(any());
        assertThat(RabbitConfig.reintentable(new IllegalStateException())).isTrue();
        assertThat(RabbitConfig.reintentable(new AmqpRejectAndDontRequeueException("x"))).isFalse();
    }

    @Test
    void elEventoLeeDecimalesYUuid() {
        EventoRecibido e = EventoRecibido.de(json.readTree("{\"eventId\":\"" + UUID.randomUUID()
            + "\",\"tipo\":\"X\",\"a\":\"1.5\",\"b\":2,\"c\":\"x\"}"));
        assertThat(e.decimal("a")).isEqualByComparingTo("1.5");
        assertThat(e.decimal("b")).isEqualByComparingTo("2");
        assertThatThrownBy(() -> e.decimal("c")).isInstanceOf(EventoInvalidoException.class);
        assertThatThrownBy(() -> e.decimal("z")).isInstanceOf(EventoInvalidoException.class);
        assertThat(e.uuidOpcional("z")).isNull();
        assertThatThrownBy(() -> EventoRecibido.de(json.readTree("1"))).isInstanceOf(EventoInvalidoException.class);
    }

    private static Message mensaje(String cuerpo) {
        return new Message(cuerpo.getBytes(StandardCharsets.UTF_8), new MessageProperties());
    }
}
