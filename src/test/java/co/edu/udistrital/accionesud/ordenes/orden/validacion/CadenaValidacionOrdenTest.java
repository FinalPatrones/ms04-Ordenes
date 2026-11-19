package co.edu.udistrital.accionesud.ordenes.orden.validacion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import co.edu.udistrital.accionesud.ordenes.dominio.LadoOrden;
import co.edu.udistrital.accionesud.ordenes.dominio.RechazoOrdenException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class CadenaValidacionOrdenTest {

    @Test
    void seDetieneAlPrimerRechazoYRespetaElOrdenDeclarado() {
        List<String> evaluadas = new ArrayList<>();
        MotivoRechazo esperado = new MotivoRechazo(RechazoOrdenException.SIN_PERMISO, "Rechazo.");
        ReglaValidacionOrden primera = contexto -> {
            evaluadas.add("primera");
            return Optional.empty();
        };
        ReglaValidacionOrden segunda = contexto -> {
            evaluadas.add("segunda");
            return Optional.of(esperado);
        };
        ReglaValidacionOrden tercera = contexto -> {
            evaluadas.add("tercera");
            return Optional.empty();
        };
        var cadena = new CadenaValidacionOrden(List.of(primera, segunda, tercera));
        assertEquals(esperado, cadena.validar(ContextoOrden.paraUsuario(true)).orElseThrow());
        assertEquals(List.of("primera", "segunda"), evaluadas);
    }

    @Test
    void confirmacionConservaFondosAntesDeMercadoYPermiteEncolar() {
        var cadena = CadenaValidacionOrden.paraConfirmacion();
        assertEquals(RechazoOrdenException.FONDOS_INSUFICIENTES, cadena.validar(
            ReglasValidacionOrdenTest.contexto(false, false, false, LadoOrden.COMPRA))
            .orElseThrow().codigo());
        assertTrue(cadena.validar(
            ReglasValidacionOrdenTest.contexto(false, true, true, LadoOrden.COMPRA)).isEmpty());
        assertTrue(cadena.validar(
            ReglasValidacionOrdenTest.contexto(true, true, false, LadoOrden.COMPRA)).isEmpty());
    }

    @Test
    void cadenaGeneralEvaluaMercadoAntesDeLasDemasReglas() {
        assertEquals(RechazoOrdenException.CONFIRMAR_ENCOLADO, new CadenaValidacionOrden().validar(
            ReglasValidacionOrdenTest.contexto(false, false, false, LadoOrden.COMPRA))
            .orElseThrow().codigo());
    }
}
