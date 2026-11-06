package co.edu.udistrital.accionesud.ordenes.eventos;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("ms04.outbox")
public record PropiedadesOutbox(
    boolean habilitado, Duration intervalo, int lote, Duration esperaConfirmacion) {}
