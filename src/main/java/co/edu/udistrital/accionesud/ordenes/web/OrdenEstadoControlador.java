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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/ordenes")
@Tag(name = OpenApiConfig.TAG_ORDENES)
@SecurityRequirement(name = OpenApiConfig.JWT)
public class OrdenEstadoControlador {

    private final ConsultaOrdenes consulta;

    /** Compatibilidad de construcción; no se utiliza para la ruta autenticada. */
    public OrdenEstadoControlador(OrdenEstadoServicio ignorado) {
        this.consulta = null;
    }

    @Autowired
    public OrdenEstadoControlador(ConsultaOrdenes consulta) {
        this.consulta = consulta;
    }

    @Operation(summary = "Historial de transiciones: quién, cuándo y por qué")
    @ApiResponse(responseCode = "200", description = "Transiciones en orden")
    @ApiResponse(responseCode = "404", description = "No existe o es de otro usuario")
    @GetMapping("/{id}/estados")
    public HistorialEstadosDto historial(@Parameter(hidden = true) UsuarioAutenticado usuario,
            @PathVariable UUID id) {
        List<TransicionEstado> transiciones = consulta.estados(usuario.id(), id);
        return new HistorialEstadosDto(id, transiciones.stream().map(TransicionEstadoDto::desde).toList());
    }
}
