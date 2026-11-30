package com.sena.cold_day.core.shared.domain;

import java.time.Instant;

/** Referencia a un archivo en el bucket. La clave es interna: nunca sale en una respuesta de la API. */
public record ArchivoAdjunto(String clave, String tipoContenido, Instant cargadoEn) {
}
