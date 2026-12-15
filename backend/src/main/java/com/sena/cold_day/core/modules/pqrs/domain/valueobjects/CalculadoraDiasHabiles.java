package com.sena.cold_day.core.modules.pqrs.domain.valueobjects;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;

public final class CalculadoraDiasHabiles {

    private static final ZoneId ZONA_COLOMBIA = ZoneId.of("America/Bogota");

    private CalculadoraDiasHabiles() {
    }

    public static Instant sumarDiasHabiles(Instant inicio, int diasHabiles) {
        if (diasHabiles <= 0) {
            return inicio;
        }
        ZonedDateTime cursor = inicio.atZone(ZONA_COLOMBIA);
        int contados = 0;
        while (contados < diasHabiles) {
            cursor = cursor.plusDays(1);
            DayOfWeek dia = cursor.getDayOfWeek();
            if (dia != DayOfWeek.SATURDAY && dia != DayOfWeek.SUNDAY) {
                contados++;
            }
        }
        return cursor.toInstant();
    }
}
