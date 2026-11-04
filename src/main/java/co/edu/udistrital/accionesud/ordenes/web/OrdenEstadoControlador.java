package co.edu.udistrital.accionesud.ordenes.web;

import co.edu.udistrital.accionesud.ordenes.servicio.OrdenEstadoServicio;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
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
        return new HistorialEstadosDto(id, servicio.historial(id).stream()
            .map(TransicionEstadoDto::desde)
            .toList());
    }
}
