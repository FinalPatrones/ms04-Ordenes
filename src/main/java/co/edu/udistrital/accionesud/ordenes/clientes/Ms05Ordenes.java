package co.edu.udistrital.accionesud.ordenes.clientes;

import co.edu.udistrital.accionesud.ordenes.dominio.RechazoOrdenException;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Cliente interno de ms05 para consultar y cancelar órdenes en el broker. */
public class Ms05Ordenes {
    private final RestClient http;
    private final JsonMapper json;

    public Ms05Ordenes(RestClient http, JsonMapper json) {
        this.http = http;
        this.json = json;
    }

    public EstadoExterno estado(UUID ordenId) {
        return consultar("/interno/ordenes/{id}/estado-externo", ordenId);
    }

    public EstadoExterno cancelar(UUID ordenId) {
        try {
            String cuerpo = http.post().uri("/interno/ordenes/{id}/cancelar", ordenId)
                .contentType(MediaType.APPLICATION_JSON).retrieve().body(String.class);
            return convertir(cuerpo);
        } catch (RestClientResponseException e) {
            throw errorDeMs05(e);
        } catch (RestClientException e) {
            throw new ServicioNoDisponibleException("ms05 no respondió", e);
        }
    }

    private EstadoExterno consultar(String ruta, UUID ordenId) {
        try {
            return convertir(http.get().uri(ruta, ordenId).retrieve().body(String.class));
        } catch (RestClientResponseException e) {
            throw errorDeMs05(e);
        } catch (RestClientException e) {
            throw new ServicioNoDisponibleException("ms05 no respondió", e);
        }
    }

    private static RuntimeException errorDeMs05(RestClientResponseException e) {
        if (e.getStatusCode().value() == 409) {
            return new RechazoOrdenException(RechazoOrdenException.NO_CANCELABLE,
                "El broker no permite cancelar la orden (ya ejecutada o aún sin enviar).");
        }
        return new ServicioNoDisponibleException("ms05 respondió " + e.getStatusCode().value(), e);
    }

    private EstadoExterno convertir(String cuerpo) {
        try {
            JsonNode n = json.readTree(cuerpo == null ? "{}" : cuerpo);
            return new EstadoExterno(n.path("estadoBroker").asString(n.path("estado").asString("")),
                n.path("cancelacionSolicitada").asBoolean(false),
                new BigDecimal(n.path("cantidadEjecutada").asString("0")),
                new BigDecimal(n.path("cantidadPendiente").asString("0")));
        } catch (Exception e) {
            throw new ServicioNoDisponibleException("ms05 respondió en un formato inesperado", e);
        }
    }

    public record EstadoExterno(String estado, boolean cancelacionSolicitada, BigDecimal cantidadEjecutada,
            BigDecimal cantidadPendiente) {
        public boolean confirmado() {
            return "canceled".equalsIgnoreCase(estado);
        }

        public boolean pendiente() {
            return "pending_cancel".equalsIgnoreCase(estado);
        }
    }
}
