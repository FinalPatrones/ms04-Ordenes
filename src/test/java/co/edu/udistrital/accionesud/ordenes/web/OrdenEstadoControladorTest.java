
package co.edu.udistrital.accionesud.ordenes.web;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import co.edu.udistrital.accionesud.ordenes.dominio.ActorOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.Orden;
import co.edu.udistrital.accionesud.ordenes.dominio.OrdenNoEncontradaException;
import co.edu.udistrital.accionesud.ordenes.servicio.ConsultaOrdenes;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

class OrdenEstadoControladorTest {

    private static final Instant AHORA =
        Instant.parse("2026-11-03T12:00:00Z");

    private static final UUID USUARIO_ID =
        UUID.fromString("11111111-1111-1111-1111-111111111111");

    private ConsultaOrdenes consulta;
    private UsuarioAutenticado usuario;
    private MockMvc mockMvc;

    @BeforeEach
    void preparar() {
        consulta = mock(ConsultaOrdenes.class);
        usuario = mock(UsuarioAutenticado.class);

        when(usuario.id()).thenReturn(USUARIO_ID);

        mockMvc = MockMvcBuilders
            .standaloneSetup(new OrdenEstadoControlador(consulta))
            .setCustomArgumentResolvers(new HandlerMethodArgumentResolver() {

                @Override
                public boolean supportsParameter(MethodParameter parameter) {
                    return parameter.getParameterType()
                        .equals(UsuarioAutenticado.class);
                }

                @Override
                public Object resolveArgument(
                        MethodParameter parameter,
                        ModelAndViewContainer mavContainer,
                        NativeWebRequest webRequest,
                        WebDataBinderFactory binderFactory) {
                    return usuario;
                }
            })
            .setControllerAdvice(new ManejadorErrores())
            .build();
    }

    @Test
    void devuelveElHistorialDeEstados() throws Exception {
        Orden orden = Orden.nueva(
            USUARIO_ID,
            "AAPL",
            ActorOrden.USUARIO,
            USUARIO_ID.toString(),
            "Creación de la orden.",
            AHORA
        );

        when(consulta.estados(USUARIO_ID, orden.getId()))
            .thenReturn(orden.getTransiciones());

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

        when(consulta.estados(USUARIO_ID, inexistente))
            .thenThrow(new OrdenNoEncontradaException(inexistente));

        mockMvc.perform(get("/ordenes/{id}/estados", inexistente))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.mensaje")
                .value("No existe la orden " + inexistente));
    }
}
