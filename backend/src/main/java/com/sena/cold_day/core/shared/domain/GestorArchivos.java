package com.sena.cold_day.core.shared.domain;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Reglas comunes de los tres flujos de archivos: la clave la genera el servidor
 * (el nombre original no entra) y los enlaces de lectura duran 5 minutos.
 */
public class GestorArchivos {

    static final Duration VIGENCIA_ENLACE = Duration.ofMinutes(5);

    private final AlmacenArchivos almacen;
    private final Clock clock;

    public GestorArchivos(AlmacenArchivos almacen, Clock clock) {
        this.almacen = almacen;
        this.clock = clock;
    }

    /** Guarda el archivo bajo {@code prefijo/uuid.ext} (el anterior, si lo hay, no se borra). */
    public ArchivoAdjunto guardar(String prefijo, ArchivoValidado archivo) {
        String clave = prefijo + "/" + UUID.randomUUID() + "." + archivo.extension();
        almacen.guardar(clave, archivo.contenido(), archivo.tipoContenido());
        return new ArchivoAdjunto(clave, archivo.tipoContenido(), Instant.now(clock));
    }

    public EnlaceArchivo enlace(ArchivoAdjunto archivo) {
        String url = almacen.enlaceTemporal(archivo.clave(), archivo.tipoContenido(), VIGENCIA_ENLACE).toString();
        return new EnlaceArchivo(url, Instant.now(clock).plus(VIGENCIA_ENLACE));
    }
}
