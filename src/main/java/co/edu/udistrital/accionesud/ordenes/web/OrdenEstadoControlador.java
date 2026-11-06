package co.edu.udistrital.accionesud.ordenes.web;

import co.edu.udistrital.accionesud.ordenes.config.OpenApiConfig;
import co.edu.udistrital.accionesud.ordenes.dominio.TransicionEstado;
import co.edu.udistrital.accionesud.ordenes.servicio.ConsultaOrdenes;
import co.edu.udistrital.accionesud.ordenes.servicio.OrdenEstadoServicio;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/ordenes")
@Tag(name = OpenApiConfig.TAG_ORDENES)
@SecurityRequirement(name = OpenApiConfig.JWT)
public class OrdenEstadoControlador {

    private final OrdenEstadoServicio servicio;
    private final ConsultaOrdenes consulta;

    public OrdenEstadoControlador(OrdenEstadoServicio servicio) {
        this(servicio, null);
    }

    @Autowired
    public OrdenEstadoControlador(OrdenEstadoServicio servicio, ConsultaOrdenes consulta) {
        this.servicio = servicio;
        this.consulta = consulta;
    }

    @Operation(summary = "Historial de transiciones: quién, cuándo y por qué")
    @ApiResponse(responseCode = "200", description = "Transiciones en orden")
    @ApiResponse(responseCode = "404", description = "No existe o es de otro usuario")
    @GetMapping("/{id}/estados")
    public HistorialEstadosDto historial(@PathVariable UUID id,
            @Parameter(hidden = true) @RequestHeader(name = UsuarioAutenticado.CABECERA_ID, required = false)
            UUID usuarioId) {
        // Desde inf01 siempre llega el usuario y solo ve sus órdenes; sin cabecera es la red backend.
        List<TransicionEstado> transiciones = usuarioId == null || consulta == null
            ? servicio.historial(id) : consulta.estados(usuarioId, id);
        return new HistorialEstadosDto(id, transiciones.stream().map(TransicionEstadoDto::desde).toList());
    }
}
