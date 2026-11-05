package co.edu.udistrital.accionesud.ordenes.web;

import java.util.List;
import java.util.UUID;

public record HistorialEstadosDto(UUID ordenId, List<TransicionEstadoDto> estados) {
}
