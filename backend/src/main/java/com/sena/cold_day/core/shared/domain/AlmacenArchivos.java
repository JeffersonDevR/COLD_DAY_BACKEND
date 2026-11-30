package com.sena.cold_day.core.shared.domain;

import java.net.URI;
import java.time.Duration;

/**
 * Puerto de almacenamiento de archivos (bucket privado). El dominio solo conoce
 * claves opacas; nunca expone credenciales ni URLs permanentes.
 */
public interface AlmacenArchivos {

    /** Guarda el contenido bajo la clave dada (no sobrescribe: las claves son unicas por subida). */
    void guardar(String clave, byte[] contenido, String tipoContenido);

    /** Enlace de lectura que vence tras la vigencia indicada. */
    URI enlaceTemporal(String clave, Duration vigencia);
}
