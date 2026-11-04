package co.edu.udistrital.accionesud.ordenes.web;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import co.edu.udistrital.accionesud.ordenes.dominio.ActorOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.EstadoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.Orden;
import co.edu.udistrital.accionesud.ordenes.dominio.OrdenNoEncontradaException;
import co.edu.udistrital.accionesud.ordenes.servicio.OrdenEstadoServicio;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class OrdenEstadoControladorTest {

    private static final Instant AHORA = Instant.parse("2026-11-03T12:00:00Z");
    private static final UUID USUARIO_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    private OrdenEstadoServicio servicio;
    private MockMvc mockMvc;

    @BeforeEach
    void preparar() {
        servicio = mock(OrdenEstadoServicio.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new OrdenEstadoControlador(servicio))
            .setControllerAdvice(new ManejadorErrores())
            .build();
    }

    @Test
    void devuelveElHistorialDeEstados() throws Exception {
        Orden orden = Orden.nueva(USUARIO_ID, "AAPL", ActorOrden.USUARIO, USUARIO_ID.toString(),
            "Creación de la orden.", AHORA);
        when(servicio.historial(orden.getId())).thenReturn(orden.getTransiciones());

        mockMvc.perform(get("/ordenes/{id}/estados", orden.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.ordenId").value(orden.getId().toString()))
            .andExpect(jsonPath("$.estados[0].numero").value(1))
            .andExpect(jsonPath("$.estados[0].estadoAnterior").value(nullValue()))
            .andExpect(jsonPath("$.estados[0].estadoNuevo").value("PENDIENTE"))
            .andExpect(jsonPath("$.estados[0].actor").value("USUARIO"))
            .andExpect(jsonPath("$.estados[0].actorId").value(USUARIO_ID.toString()))
            .andExpect(jsonPath("$.estados[0].motivo").value("Creación de la orden."))
            .andExpect(jsonPath("$.estados[0].ocurridaEn").value(AHORA.toString()));
    }

    @Test
    void devuelve404SiLaOrdenNoExiste() throws Exception {
        UUID inexistente = UUID.randomUUID();
        when(servicio.historial(inexistente)).thenThrow(new OrdenNoEncontradaException(inexistente));

        mockMvc.perform(get("/ordenes/{id}/estados", inexistente))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.mensaje").value("No existe la orden " + inexistente));
    }
}
