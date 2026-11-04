package co.edu.udistrital.accionesud.ordenes.eventos;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "ms04.outbox.habilitado", havingValue = "true", matchIfMissing = true)
public class ProgramacionConfig {
}
