package co.edu.udistrital.accionesud.ordenes.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Conexión de solo lectura a la réplica db02. */
@ConfigurationProperties("ms04.db02")
public record Db02Properties(String url, String username, String password) {
}
