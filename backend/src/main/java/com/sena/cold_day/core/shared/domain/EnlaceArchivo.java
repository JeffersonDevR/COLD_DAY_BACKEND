package com.sena.cold_day.core.shared.domain;

import java.time.Instant;

/** Enlace de lectura que vence solo; nunca se guarda ni se registra en logs. */
public record EnlaceArchivo(String url, Instant venceEn) {
}
