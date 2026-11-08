package co.edu.udistrital.accionesud.ordenes.dominio;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * Vencimiento de una orden en cola: la medianoche (hora del mercado) que cierra el
 * {@code dias}-ésimo día hábil siguiente a la confirmación. Hábil = lunes a viernes que no
 * sea feriado del mercado. Ej.: confirmada el sábado, con 2 días → vence el miércoles a las 00:00.
 */
public final class Vencimiento {

    private static final Set<DayOfWeek> FIN_DE_SEMANA = EnumSet.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY);

    private Vencimiento() {
    }

    public static Instant calcular(Instant confirmada, ZoneId zona, Set<LocalDate> feriados, int dias) {
        Objects.requireNonNull(confirmada, "confirmada");
        Objects.requireNonNull(zona, "zona");
        Objects.requireNonNull(feriados, "feriados");
        if (dias < 1) {
            throw new IllegalArgumentException("Los días hábiles deben ser al menos 1");
        }
        LocalDate dia = confirmada.atZone(zona).toLocalDate();
        int contados = 0;
        while (contados < dias) {
            dia = dia.plusDays(1);
            if (esHabil(dia, feriados)) {
                contados++;
            }
        }
        return dia.plusDays(1).atStartOfDay(zona).toInstant();
    }

    static boolean esHabil(LocalDate dia, Set<LocalDate> feriados) {
        return !FIN_DE_SEMANA.contains(dia.getDayOfWeek()) && !feriados.contains(dia);
    }
}
