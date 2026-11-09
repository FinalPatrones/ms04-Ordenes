package co.edu.udistrital.accionesud.ordenes.clientes;

import co.edu.udistrital.accionesud.ordenes.dominio.LadoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.RechazoOrdenException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Adaptadores HTTP de ms02, ms03 y ms06 por la red backend (sin JWT: los endpoints son
 * de catálogo o {@code /interno/*}). Timeouts cortos: la previsualización debe responder
 * rápido y la saga reintenta lo que falle.
 */
@Configuration
public class ClientesHttp {

    private static final Logger LOG = LoggerFactory.getLogger(ClientesHttp.class);

    static RestClient cliente(RestClient.Builder constructor, String url, Duration timeout) {
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(timeout);
        fabrica.setReadTimeout(timeout);
        // Siempre JSON: un servicio Django/DRF podría responder su vista HTML si el Accept lo admite.
        return constructor.clone().baseUrl(url).requestFactory(fabrica)
            .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE).build();
    }

    @Bean
    Mercados mercados(RestClient.Builder constructor, JsonMapper json,
            @Value("${ms04.ms02.url:http://ms02:8000}") String url,
            @Value("${ms04.clientes.timeout:4s}") Duration timeout) {
        return new Ms02(cliente(constructor, url, timeout), json);
    }

    @Bean
    Cotizaciones cotizaciones(RestClient.Builder constructor, JsonMapper json,
            @Value("${ms04.ms03.url:http://ms03:8080}") String url,
            @Value("${ms04.clientes.timeout:4s}") Duration timeout) {
        return new Ms03(cliente(constructor, url, timeout), json);
    }

    @Bean
    Ms05Ordenes ordenesBroker(RestClient.Builder constructor, JsonMapper json,
            @Value("${ms04.ms05.url:http://ms05:8000}") String url,
            @Value("${ms04.ms05.token-interno:}") String tokenInterno,
            @Value("${ms04.clientes.timeout:4s}") Duration timeout) {
        // ms05 exige X-Internal-Token en /interno/*; sin él respondería 401.
        RestClient.Builder base = tokenInterno.isBlank() ? constructor
            : constructor.clone().defaultHeader("X-Internal-Token", tokenInterno);
        return new Ms05Ordenes(cliente(base, url, timeout), json);
    }

    @Bean
    Fondos fondos(RestClient.Builder constructor, JsonMapper json,
            @Value("${ms04.ms06.url:http://ms06:8080}") String url,
            @Value("${ms04.clientes.timeout:4s}") Duration timeout) {
        return new Ms06(cliente(constructor, url, timeout), json);
    }

    static <T> T llamar(String servicio, Supplier<T> llamada) {
        try {
            return llamada.get();
        } catch (RestClientResponseException e) {
            throw e;
        } catch (RestClientException e) {
            throw new ServicioNoDisponibleException(servicio + " no respondió", e);
        }
    }

    /**
     * Lee el JSON de un servicio. Si no es JSON (p. ej. una página HTML de error o de un
     * proxy), es una falla del servicio: 503 con el nombre del servicio, nunca un 500.
     */
    static JsonNode leer(JsonMapper json, String servicio, String cuerpo) {
        try {
            return json.readTree(cuerpo == null ? "" : cuerpo);
        } catch (JacksonException e) {
            String inicio = cuerpo == null ? "" : cuerpo.substring(0, Math.min(cuerpo.length(), 120));
            LOG.error("{} respondió algo que no es JSON: {}", servicio, inicio.replaceAll("\\s+", " "));
            throw new ServicioNoDisponibleException(servicio + " respondió en un formato inesperado", e);
        }
    }

    static String texto(JsonNode nodo) {
        return nodo.isNumber() ? nodo.decimalValue().toPlainString() : nodo.asString("");
    }

    /** ms02: {@code GET /acciones/{ticker}} y {@code GET /mercados/{codigo}/estado}. */
    static class Ms02 implements Mercados {

        private final RestClient http;
        private final JsonMapper json;

        Ms02(RestClient http, JsonMapper json) {
            this.http = http;
            this.json = json;
        }

        @Override
        public Optional<Accion> accion(String ticker) {
            try {
                JsonNode a = leer(json, "ms02", llamar("ms02", () -> http.get().uri("/acciones/{t}", ticker)
                    .retrieve().body(String.class)));
                return Optional.of(new Accion(a.path("ticker").asString(ticker), a.path("empresa").asString(""),
                    a.path("codigoMercado").asString(""), a.path("habilitada").asBoolean(false)));
            } catch (RestClientResponseException e) {
                if (e.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
                    return Optional.empty();
                }
                throw new ServicioNoDisponibleException("ms02 respondió " + e.getStatusCode().value(), e);
            }
        }

        @Override
        public EstadoMercado estado(String mercadoCodigo) {
            try {
                JsonNode e = leer(json, "ms02", llamar("ms02", () -> http.get()
                    .uri("/mercados/{c}/estado", mercadoCodigo)
                    .retrieve().body(String.class)));
                String apertura = e.path("proximaApertura").asString("");
                return new EstadoMercado(e.path("abierto").asBoolean(false),
                    apertura.isBlank() ? null : Instant.parse(apertura));
            } catch (RestClientResponseException ex) {
                throw new ServicioNoDisponibleException("ms02 respondió " + ex.getStatusCode().value(), ex);
            }
        }

        @Override
        public Calendario calendario(String mercadoCodigo) {
            try {
                JsonNode c = leer(json, "ms02", llamar("ms02", () -> http.get()
                    .uri("/mercados/{c}/calendario", mercadoCodigo)
                    .retrieve().body(String.class)));
                Set<LocalDate> feriados = new HashSet<>();
                for (JsonNode f : c.path("feriados")) {
                    String fecha = f.path("fecha").asString("");
                    if (!fecha.isBlank()) {
                        feriados.add(LocalDate.parse(fecha));
                    }
                }
                return new Calendario(ZoneId.of(c.path("zonaHoraria").asString("America/New_York")),
                    Set.copyOf(feriados));
            } catch (RestClientResponseException ex) {
                throw new ServicioNoDisponibleException("ms02 respondió " + ex.getStatusCode().value(), ex);
            }
        }
    }

    /** ms03: {@code GET /cotizaciones/{ticker}}. */
    static class Ms03 implements Cotizaciones {

        private final RestClient http;
        private final JsonMapper json;

        Ms03(RestClient http, JsonMapper json) {
            this.http = http;
            this.json = json;
        }

        @Override
        public Optional<BigDecimal> ultimoPrecio(String ticker) {
            try {
                JsonNode c = leer(json, "ms03", llamar("ms03", () -> http.get().uri("/cotizaciones/{t}", ticker)
                    .retrieve().body(String.class)));
                String precio = texto(c.path("ultimoPrecio"));
                return precio.isBlank() ? Optional.empty() : Optional.of(new BigDecimal(precio));
            } catch (RestClientResponseException e) {
                if (e.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
                    return Optional.empty();
                }
                throw new ServicioNoDisponibleException("ms03 respondió " + e.getStatusCode().value(), e);
            }
        }
    }

    /** ms06: {@code /interno/comisiones/calcular}, {@code /interno/fondos/validar} y {@code /interno/reservas}. */
    static class Ms06 implements Fondos {

        private final RestClient http;
        private final JsonMapper json;

        Ms06(RestClient http, JsonMapper json) {
            this.http = http;
            this.json = json;
        }

        @Override
        public Comision comision(String mercadoCodigo, BigDecimal base) {
            JsonNode c = post("/interno/comisiones/calcular", Map.of("mercadoCodigo", mercadoCodigo, "base", base));
            return new Comision(new BigDecimal(texto(c.path("base"))), new BigDecimal(texto(c.path("porcentaje"))),
                new BigDecimal(texto(c.path("total"))));
        }

        @Override
        public Validacion validar(UUID usuarioId, LadoOrden lado, String ticker, BigDecimal cantidad,
                BigDecimal monto) {
            Map<String, Object> cuerpo = new LinkedHashMap<>();
            cuerpo.put("usuarioId", usuarioId);
            cuerpo.put("lado", lado);
            cuerpo.put("ticker", ticker);
            cuerpo.put("cantidad", cantidad);
            cuerpo.put("monto", monto);
            JsonNode v = post("/interno/fondos/validar", cuerpo);
            return new Validacion(v.path("suficiente").asBoolean(false), new BigDecimal(texto(v.path("disponible"))),
                new BigDecimal(texto(v.path("requerido"))));
        }

        @Override
        public UUID reservar(UUID ordenId, UUID usuarioId, LadoOrden lado, String ticker, String mercadoCodigo,
                BigDecimal cantidad, BigDecimal monto) {
            Map<String, Object> cuerpo = new LinkedHashMap<>();
            cuerpo.put("ordenId", ordenId);
            cuerpo.put("usuarioId", usuarioId);
            cuerpo.put("lado", lado);
            cuerpo.put("ticker", ticker);
            cuerpo.put("mercadoCodigo", mercadoCodigo);
            cuerpo.put("cantidad", cantidad);
            cuerpo.put("monto", monto);
            return UUID.fromString(post("/interno/reservas", cuerpo).path("reservaId").asString());
        }

        @Override
        public void liberar(UUID reservaId) {
            try {
                llamar("ms06", () -> http.delete().uri("/interno/reservas/{id}", reservaId).retrieve()
                    .toBodilessEntity());
            } catch (RestClientResponseException e) {
                if (e.getStatusCode().value() != HttpStatus.NOT_FOUND.value()) {
                    throw new ServicioNoDisponibleException("ms06 respondió " + e.getStatusCode().value(), e);
                }
            }
        }

        private JsonNode post(String ruta, Object cuerpo) {
            try {
                return leer(json, "ms06", llamar("ms06", () -> http.post().uri(ruta)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(cuerpo).retrieve().body(String.class)));
            } catch (RestClientResponseException e) {
                if (e.getStatusCode().value() == HttpStatus.CONFLICT.value()) {
                    JsonNode problema = leer(json, "ms06", e.getResponseBodyAsString());
                    throw new RechazoOrdenException(problema.path("codigo").asString("FONDOS_INSUFICIENTES"),
                        problema.path("detail").asString("ms06 rechazó la operación"), e);
                }
                throw new ServicioNoDisponibleException("ms06 respondió " + e.getStatusCode().value(), e);
            }
        }
    }
}
