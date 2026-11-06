package co.edu.udistrital.accionesud.ordenes.integracion;

import java.math.BigDecimal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class Ms03CotizacionCliente {

  private final RestClient cliente;

  public Ms03CotizacionCliente(
      RestClient.Builder builder,
      @Value("${ms03.cotizaciones.base-url:http://ms03:8080}") String baseUrl) {
    this.cliente = builder.baseUrl(baseUrl).build();
  }

  public CotizacionReferencia consultar(String ticker) {
    CotizacionMs03Dto cotizacion;
    try {
      cotizacion =
          cliente
              .get()
              .uri("/cotizaciones/{ticker}", ticker)
              .retrieve()
              .onStatus(
                  status -> status.value() == 404,
                  (request, response) -> {
                    throw new CotizacionNoEncontradaException(ticker);
                  })
              .onStatus(
                  HttpStatusCode::is5xxServerError,
                  (request, response) -> {
                    throw new CotizacionNoDisponibleException(
                        "ms03 no pudo consultar la cotización de " + ticker);
                  })
              .onStatus(
                  status -> status.is4xxClientError() && status.value() != 404,
                  (request, response) -> {
                    throw new CotizacionSolicitudInvalidaException(
                        "ms03 rechazó la consulta de cotización para "
                            + ticker
                            + " con HTTP "
                            + response.getStatusCode().value());
                  })
              .body(CotizacionMs03Dto.class);
    } catch (CotizacionNoEncontradaException
        | CotizacionNoDisponibleException
        | CotizacionSolicitudInvalidaException e) {
      throw e;
    } catch (ResourceAccessException e) {
      throw new CotizacionNoDisponibleException(
          "No fue posible conectarse con ms03 para consultar " + ticker, e);
    } catch (RestClientException e) {
      throw new CotizacionNoDisponibleException(
          "No fue posible obtener la cotización de " + ticker + " desde ms03", e);
    }

    if (cotizacion == null
        || cotizacion.ultimoPrecio() == null
        || cotizacion.ultimoPrecio().signum() <= 0
        || cotizacion.precioEn() == null) {
      throw new CotizacionNoDisponibleException(
          "ms03 devolvió una cotización incompleta para " + ticker);
    }
    if (cotizacion.ticker() == null || !cotizacion.ticker().equalsIgnoreCase(ticker)) {
      throw new CotizacionInconsistenteException(ticker, cotizacion.ticker());
    }
    if (cotizacion.desactualizado()) {
      throw new CotizacionDesactualizadaException(ticker);
    }
    return new CotizacionReferencia(cotizacion.ultimoPrecio(), cotizacion.precioEn());
  }

  public record CotizacionReferencia(BigDecimal precio, java.time.Instant precioEn) {}
}
