package co.edu.udistrital.accionesud.ordenes.web;

import co.edu.udistrital.accionesud.ordenes.config.OpenApiConfig;
import co.edu.udistrital.accionesud.ordenes.dominio.Orden;
import co.edu.udistrital.accionesud.ordenes.repositorio.OrdenRepositorio;
import co.edu.udistrital.accionesud.ordenes.repositorio.SagaRepositorio;
import co.edu.udistrital.accionesud.ordenes.servicio.Previsualizacion;
import co.edu.udistrital.accionesud.ordenes.servicio.PrevisualizacionServicio;
import co.edu.udistrital.accionesud.ordenes.servicio.SolicitudOrden;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints {@code /interno/ordenes} para ms12 (escenario 6): solo red backend, sin JWT
 * (inf01 responde 404 a {@code /interno/}). ms12 previsualiza la orden del comisionista a
 * nombre del cliente antes de firmarla y consulta el estado de las que firmó.
 */
@RestController
@RequestMapping("/interno/ordenes")
@Tag(name = OpenApiConfig.TAG_INTERNO)
public class InternoOrdenesControlador {

    private static final int MAXIMO_IDS = 200;

    private final PrevisualizacionServicio previsualizacion;
    private final OrdenRepositorio ordenes;
    private final SagaRepositorio saga;

    public InternoOrdenesControlador(PrevisualizacionServicio previsualizacion, OrdenRepositorio ordenes,
            SagaRepositorio saga) {
        this.previsualizacion = previsualizacion;
        this.ordenes = ordenes;
        this.saga = saga;
    }

    @Operation(summary = "Previsualiza una orden a nombre de un usuario (ms12)",
        description = "Lo mismo que /ordenes/previsualizar, con el saldo y las acciones del usuario indicado.")
    @ApiResponse(responseCode = "200", description = "Previsualización")
    @ApiResponse(responseCode = "400", description = "Datos inválidos")
    @ApiResponse(responseCode = "422", description = "Acción deshabilitada o tipo de orden no permitido")
    @PostMapping("/previsualizar")
    public Previsualizacion previsualizar(@Valid @RequestBody SolicitudInterna cuerpo) {
        return previsualizacion.calcular(cuerpo.usuarioId(), cuerpo.orden());
    }

    @Operation(summary = "Estado de varias órdenes por id (ms12)",
        description = "Las que no existen no aparecen. Máximo 200 ids.")
    @ApiResponse(responseCode = "200", description = "Órdenes encontradas, la más reciente primero")
    @GetMapping
    @Transactional(readOnly = true)
    public List<OrdenInternaDto> estado(@RequestParam @Size(max = MAXIMO_IDS) List<UUID> ids) {
        List<UUID> pedidas = ids.stream().distinct().limit(MAXIMO_IDS).toList();
        Map<UUID, SagaRepositorio.Ejecutado> ejecutados = saga.ejecutados(pedidas);
        return ordenes.findAllById(pedidas).stream()
            .sorted(Comparator.comparing(Orden::getCreadaEn).reversed())
            .map(o -> new OrdenInternaDto(o.getUsuarioId(), o.getComisionistaId(), OrdenDto.de(o,
                // Sin ejecuciones la agregación no trae la orden: se pide sola (cantidad 0).
                ejecutados.containsKey(o.getId()) ? ejecutados.get(o.getId()) : saga.ejecutado(o.getId()), null)))
            .toList();
    }

    /** {@code orden} es la misma solicitud del ticket del inversionista. */
    public record SolicitudInterna(@NotNull UUID usuarioId, @NotNull @Valid SolicitudOrden orden) {
    }

    /** La orden con su dueño y el comisionista que la firmó. */
    public record OrdenInternaDto(UUID usuarioId, UUID comisionistaId, OrdenDto orden) {
    }
}
