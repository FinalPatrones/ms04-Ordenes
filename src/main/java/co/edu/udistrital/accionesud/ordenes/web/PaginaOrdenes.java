package co.edu.udistrital.accionesud.ordenes.web;

import java.util.List;

/** Respuesta paginada del historial de órdenes. */
public record PaginaOrdenes(
        List<OrdenDto> content,
        int page,
        int size,
        long totalElements,
        int totalPages) {
}
