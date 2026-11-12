package co.edu.udistrital.accionesud.ordenes.config;

import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.datasource.LazyConnectionDataSourceProxy;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.boot.jdbc.autoconfigure.DataSourceProperties;
import org.springframework.jdbc.datasource.lookup.AbstractRoutingDataSource;

/** Enruta las transacciones de lectura de ms04 a db02 y las escrituras a db01. */
@Configuration
public class Db02DataSourceConfig {

    private static final Logger LOG = LoggerFactory.getLogger(Db02DataSourceConfig.class);

    @Bean
    @ConfigurationProperties("spring.datasource")
    DataSourceProperties db01DataSourceProperties() {
        return new DataSourceProperties();
    }

        
    @Bean
    DataSource db01DataSource(
            @Qualifier("db01DataSourceProperties") DataSourceProperties propiedades) {
        return propiedades.initializeDataSourceBuilder().build();
    }

    /**
     * Réplica db02. Mientras no exista en la VPS (inf05, pendiente), sin
     * DB02_JDBC_DATABASE_URL las lecturas de historial van al primario db01.
     */
    @Bean
    DataSource db02DataSource(Db02Properties propiedades,
            @Qualifier("db01DataSource") DataSource db01DataSource) {
        if (propiedades.url() == null || propiedades.url().isBlank()) {
            LOG.warn("DB02_JDBC_DATABASE_URL vacío: el historial se lee del primario db01");
            return db01DataSource;
        }
        return DataSourceBuilder.create()
            .url(propiedades.url())
            .username(propiedades.username())
            .password(propiedades.password())
            .build();
    }

    @Bean
    @Primary
    DataSource dataSource(@Qualifier("db01DataSource") DataSource db01DataSource,
            @Qualifier("db02DataSource") DataSource db02DataSource) {
        AbstractRoutingDataSource enrutador = new AbstractRoutingDataSource() {
            @Override
            protected Object determineCurrentLookupKey() {
                return TransactionSynchronizationManager.isCurrentTransactionReadOnly() ? "db02" : "db01";
            }
        };
        enrutador.setTargetDataSources(java.util.Map.of("db01", db01DataSource, "db02", db02DataSource));
        enrutador.setDefaultTargetDataSource(db01DataSource);
        enrutador.afterPropertiesSet();
        return new LazyConnectionDataSourceProxy(enrutador);
    }
}
