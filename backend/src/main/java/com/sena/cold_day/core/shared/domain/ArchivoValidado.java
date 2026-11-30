package com.sena.cold_day.core.shared.domain;

/** Contenido ya validado: el tipo y la extension salen de los bytes, no del cliente. */
public record ArchivoValidado(byte[] contenido, String tipoContenido, String extension) {
}
