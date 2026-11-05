package co.edu.udistrital.accionesud.ordenes;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** PostgreSQL 17 real compartido por las pruebas que levantan el contexto (Flyway V1–V3). */
@SuppressWarnings("PMD.AbstractClassWithoutAbstractMethod")
public abstract class PruebaConPostgres {

    @SuppressWarnings("resource")
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine")
        .withDatabaseName("bd_ordenes").withUsername("ms04").withPassword("ms04");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void conexion(DynamicPropertyRegistry registro) {
        registro.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registro.add("spring.datasource.username", POSTGRES::getUsername);
        registro.add("spring.datasource.password", POSTGRES::getPassword);
        registro.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
    }
}
