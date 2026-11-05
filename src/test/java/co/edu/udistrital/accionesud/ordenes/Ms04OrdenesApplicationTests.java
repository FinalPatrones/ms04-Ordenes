package co.edu.udistrital.accionesud.ordenes;

import static org.assertj.core.api.Assertions.assertThat;

import co.edu.udistrital.accionesud.ordenes.servicio.OrdenServicio;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class Ms04OrdenesApplicationTests extends PruebaConPostgres {

    @Autowired
    private OrdenServicio ordenes;

    @Test
    void contextLoads() {
        assertThat(ordenes).isNotNull();
    }
}
