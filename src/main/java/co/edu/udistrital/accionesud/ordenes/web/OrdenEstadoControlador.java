package co.edu.udistrital.accionesud.ordenes.web;

import co.edu.udistrital.accionesud.ordenes.servicio.OrdenEstadoServicio;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/ordenes")
public class OrdenEstadoControlador {

  private final OrdenEstadoServicio servicio;

  public OrdenEstadoControlador(OrdenEstadoServicio servicio) {
    this.servicio = servicio;
  }

  @GetMapping("/{id}/estados")
  public HistorialEstadosDto historial(@PathVariable UUID id) {
    return new HistorialEstadosDto(
        id, servicio.historial(id).stream().map(TransicionEstadoDto::desde).toList());
  }

  @PostMapping
  public ResponseEntity<OrdenDto> crear(
      @RequestHeader("X-Usuario-Id") UUID usuarioId,
      @Valid @RequestBody CrearOrdenRequest request) {
    OrdenDto respuesta =
        OrdenDto.desde(
            servicio.crearOrden(
                usuarioId,
                request.ticker(),
                request.tipoOrden(),
                request.lado(),
                request.cantidad(),
                request.precioLimite(),
                request.precioStop(),
                request.vigencia()));
    return ResponseEntity.created(URI.create("/ordenes/" + respuesta.id())).body(respuesta);
  }
}
