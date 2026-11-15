package co.edu.udistrital.accionesud.ordenes.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.tags.Tag;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Documentación OpenAPI de ms04 (repositorios/CLAUDE.md §10): {@code /docs/openapi.json} y
 * Swagger UI en {@code /docs/}; por inf01, {@code /ms04/docs/} solo por la IP.
 */
@Configuration
public class OpenApiConfig implements WebMvcConfigurer {

    public static final String JWT = "jwt";
    public static final String TAG_ORDENES = "Órdenes";
    public static final String TAG_INTERNO = "Interno · solo red backend";

    @Bean
    OpenAPI documentacionMs04() {
        return new OpenAPI()
            .info(new Info().title("ms04 · Órdenes").version("v1").description("""
                Previsualización, creación y seguimiento de órdenes MARKET y LIMIT con la saga orquestada \
                (reserva en ms06, OrdenLista a ms05, ejecución o compensación). Máquina de 11 estados con \
                historial. Errores en RFC 9457 con `codigo`. Contrato completo: contratos.md del repositorio."""))
            .servers(List.of(
                new Server().url("/api").description("Público, a través de inf01 (/api/<ruta>)"),
                new Server().url("/").description("Directo al servicio (red backend o local)")))
            .components(new Components().addSecuritySchemes(JWT, new SecurityScheme()
                .type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")
                .description("Access token de ms01. inf01 lo valida y reenvía X-Usuario-Id, X-Usuario-Roles y "
                    + "X-Usuario-Estado.")))
            .tags(List.of(new Tag().name(TAG_ORDENES).description(
                "Compra y venta con previsualización de comisión (HU-24, HU-25, HU-28)"),
                new Tag().name(TAG_INTERNO).description("ms12 (escenario 6); inf01 no publica /interno/.")));
    }

    @Override
    public void addViewControllers(ViewControllerRegistry registro) {
        registro.addRedirectViewController("/docs", "/docs/index.html");
        registro.addRedirectViewController("/docs/", "/docs/index.html");
    }
}
