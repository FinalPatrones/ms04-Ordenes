package co.edu.udistrital.accionesud.ordenes.web;

import co.edu.udistrital.accionesud.ordenes.config.OpenApiConfig;
import co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.LadoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.RechazoOrdenException;
import co.edu.udistrital.accionesud.ordenes.dominio.TipoOrden;
import co.edu.udistrital.accionesud.ordenes.servicio.Capacidad;
import co.edu.udistrital.accionesud.ordenes.servicio.ConsultaOrdenes;
import co.edu.udistrital.accionesud.ordenes.servicio.OrdenServicio;
import co.edu.udistrital.accionesud.ordenes.servicio.Previsualizacion;
import co.edu.udistrital.accionesud.ordenes.servicio.PrevisualizacionServicio;
import co.edu.udistrital.accionesud.ordenes.servicio.SolicitudOrden;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Compra y venta MARKET y LIMIT con previsualización (CU-02 · CU-10 · HU-24 · HU-25 · HU-28). */
@RestController
@RequestMapping("/ordenes")
@Tag(name = OpenApiConfig.TAG_ORDENES)
@SecurityRequirement(name = OpenApiConfig.JWT)
@Validated
public class OrdenControlador {

    private final PrevisualizacionServicio previsualizacion;
    private final OrdenServicio ordenes;
    private final ConsultaOrdenes consulta;

    public OrdenControlador(PrevisualizacionServicio previsualizacion, OrdenServicio ordenes,
            ConsultaOrdenes consulta) {
        this.previsualizacion = previsualizacion;
        this.ordenes = ordenes;
        this.consulta = consulta;
    }

    @Operation(summary = "Calcula valor, comisión, total y saldo suficiente sin crear la orden",
        description = "MARKET usa el último precio de ms03 como referencia; LIMIT, el precio límite. La comisión "
            + "la calcula ms06 con el porcentaje vigente del mercado.")
    @ApiResponse(responseCode = "200", description = "Previsualización")
    @ApiResponse(responseCode = "400", description = "Datos inválidos (`errores` por campo)")
    @ApiResponse(responseCode = "422", description = "Acción no disponible o tipo no soportado")
    @ApiResponse(responseCode = "503", description = "ms02, ms03 o ms06 no respondieron")
    @PostMapping("/previsualizar")
    public Previsualizacion previsualizar(@Parameter(hidden = true) UsuarioAutenticado usuario,
            @Valid @RequestBody SolicitudOrden solicitud) {
        return previsualizacion.calcular(usuario.id(), solicitud);
    }

    @Operation(summary = "Confirma y crea la orden (inicia la saga)",
        description = "Con el mercado abierto reserva en ms06 y la envía (ENVIADA). Con el mercado cerrado exige "
            + "confirmarEncolado=true y la deja PENDIENTE en cola hasta la apertura. La cabecera Idempotency-Key "
            + "evita duplicados por doble clic.")
    @ApiResponse(responseCode = "201", description = "Orden creada (ENVIADA, PENDIENTE en cola o RECHAZADA)")
    @ApiResponse(responseCode = "403", description = "No es un inversionista ACTIVO (SIN_PERMISO)")
    @ApiResponse(responseCode = "409",
        description = "FONDOS_INSUFICIENTES, ACCIONES_INSUFICIENTES o CONFIRMAR_ENCOLADO")
    @ApiResponse(responseCode = "422", description = "Acción no disponible o tipo no soportado")
    @ApiResponse(responseCode = "503", description = "ms02, ms03 o ms06 no respondieron")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrdenDto crear(@Parameter(hidden = true) UsuarioAutenticado usuario,
            @RequestHeader(name = "Idempotency-Key", required = false) String clave,
            @Valid @RequestBody SolicitudOrden solicitud) {
        if (!usuario.puedeOperar()) {
            throw new RechazoOrdenException(RechazoOrdenException.SIN_PERMISO,
                "La cuenta no puede crear órdenes en este momento");
        }
        return consulta.dto(ordenes.crear(usuario.id(), solicitud, clave));
    }

    @Operation(summary = "Historial paginado de órdenes del usuario",
        description = "Combina filtros por estado, ticker, tipo, lado y rango de fechas. "
            + "Las consultas se dirigen a db02.")
    @ApiResponse(responseCode = "200", description = "Órdenes paginadas, de la más reciente a la más vieja")
    @GetMapping
    public PaginaOrdenes historial(@Parameter(hidden = true) UsuarioAutenticado usuario,
            @RequestParam(required = false) EstadoOrden estado, @RequestParam(required = false) String ticker,
            @RequestParam(required = false) TipoOrden tipoOrden, @RequestParam(required = false) LadoOrden lado,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant hasta,
            @RequestParam(name = "page", defaultValue = "0") @Min(0) int pagina,
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int tamano) {
        return consulta.historial(usuario.id(), estado, ticker, tipoOrden, lado, desde, hasta, pagina, tamano);
    }

    @Operation(summary = "Cuánto puede comprar y vender de una acción",
        description = "Acciones enteras que alcanzan con el saldo disponible (ya descuenta lo apartado en otras "
            + "órdenes, también las de la cola), pagando la comisión vigente y, a mercado, el margen por cambio "
            + "de precio. maximoVenta son las acciones libres. LIMIT usa el precio límite.")
    @ApiResponse(responseCode = "200", description = "Capacidad de compra y venta")
    @ApiResponse(responseCode = "422", description = "Acción no disponible, tipo no soportado o LIMIT sin precio")
    @ApiResponse(responseCode = "503", description = "ms02, ms03 o ms06 no respondieron")
    @GetMapping("/capacidad")
    public Capacidad capacidad(@Parameter(hidden = true) UsuarioAutenticado usuario,
            @RequestParam @NotBlank String ticker, @RequestParam(defaultValue = "MARKET") TipoOrden tipo,
            @RequestParam(required = false) BigDecimal precioLimite) {
        return previsualizacion.capacidad(usuario.id(), ticker, tipo, precioLimite);
    }

    @Operation(summary = "Órdenes abiertas: en cola, enviadas o en ejecución")
    @ApiResponse(responseCode = "200", description = "Órdenes pendientes")
    @GetMapping("/pendientes")
    public List<OrdenDto> pendientes(@Parameter(hidden = true) UsuarioAutenticado usuario) {
        return consulta.pendientes(usuario.id());
    }

    @Operation(summary = "Detalle de la orden con lo ejecutado y el precio promedio")
    @ApiResponse(responseCode = "200", description = "Orden")
    @ApiResponse(responseCode = "404", description = "No existe o es de otro usuario")
    @GetMapping("/{id}")
    public OrdenDto detalle(@Parameter(hidden = true) UsuarioAutenticado usuario, @PathVariable UUID id) {
        return consulta.detalle(usuario.id(), id);
    }

    @Operation(summary = "Cancela una orden que aún no llegó al broker (PENDIENTE o en cola)")
    @ApiResponse(responseCode = "200", description = "Orden CANCELADA")
    @ApiResponse(responseCode = "404", description = "No existe o es de otro usuario")
    @ApiResponse(responseCode = "409", description = "Ya está en el broker (NO_CANCELABLE)")
    @PostMapping("/{id}/cancelar")
    public ResponseEntity<OrdenDto> cancelar(@Parameter(hidden = true) UsuarioAutenticado usuario,
            @PathVariable UUID id) {
        var orden = ordenes.cancelar(usuario.id(), id);
        var dto = consulta.dto(orden);
        return orden.getEstado() == EstadoOrden.CANCELADA
            ? ResponseEntity.ok(dto) : ResponseEntity.accepted().body(dto);
    }
}
