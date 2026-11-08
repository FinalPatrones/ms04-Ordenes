package co.edu.udistrital.accionesud.ordenes.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Set;
import org.junit.jupiter.api.Test;

class VencimientoTest {

    private static final ZoneId NY = ZoneId.of("America/New_York");

    private static Instant medianoche(String fecha) {
        return LocalDate.parse(fecha).atStartOfDay(NY).toInstant();
    }

    @Test
    void confirmadaElSabadoVenceElMiercolesAMedianoche() {
        // Sábado 7-nov-2026 22:00 en Nueva York → hábiles lunes 9 y martes 10.
        Instant sabado = Instant.parse("2026-11-08T03:00:00Z");
        assertThat(Vencimiento.calcular(sabado, NY, Set.of(), 2)).isEqualTo(medianoche("2026-11-11"));
    }

    @Test
    void confirmadaElViernesDespuesDelCierreSaltaElFinDeSemana() {
        Instant viernes = Instant.parse("2026-11-06T22:00:00Z");
        assertThat(Vencimiento.calcular(viernes, NY, Set.of(), 2)).isEqualTo(medianoche("2026-11-11"));
    }

    @Test
    void losFeriadosDelMercadoNoCuentan() {
        // Miércoles 25-nov; jueves 26 es Thanksgiving → hábiles viernes 27 y lunes 30.
        Instant miercoles = Instant.parse("2026-11-25T22:00:00Z");
        Set<LocalDate> feriados = Set.of(LocalDate.parse("2026-11-26"));
        assertThat(Vencimiento.calcular(miercoles, NY, feriados, 2)).isEqualTo(medianoche("2026-12-01"));
    }

    @Test
    void laFechaDeConfirmacionSeTomaEnLaZonaDelMercado() {
        // 03:00 UTC del martes es todavía lunes en Nueva York.
        Instant lunesEnNy = Instant.parse("2026-11-10T03:00:00Z");
        assertThat(Vencimiento.calcular(lunesEnNy, NY, Set.of(), 2)).isEqualTo(medianoche("2026-11-12"));
    }

    @Test
    void exigeAlMenosUnDia() {
        assertThatThrownBy(() -> Vencimiento.calcular(Instant.now(), NY, Set.of(), 0))
            .isInstanceOf(IllegalArgumentException.class);
        assertThat(Vencimiento.esHabil(LocalDate.parse("2026-11-07"), Set.of())).isFalse();
    }
}
