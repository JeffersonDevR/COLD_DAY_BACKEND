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

    /**
     * Lee el contenido completo de un archivo (para analizarlo en el servidor, p. ej. el OCR del comprobante).
     * {@code ArchivoNoEncontradoException} si la clave no existe; nunca devuelve mas de 10 MB.
     */
    byte[] leer(String clave);

    /** Enlace de lectura que vence tras la vigencia; fuerza el tipo y la visualizacion en linea del archivo. */
    URI enlaceTemporal(String clave, String tipoContenido, Duration vigencia);
}
