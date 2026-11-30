package com.sena.cold_day.core.shared.domain;

/** El bucket no tiene variables de entorno: las rutas de archivo responden 503. */
public class AlmacenNoConfiguradoException extends RuntimeException {
    public AlmacenNoConfiguradoException() {
        super("El almacenamiento de archivos no esta configurado");
    }
}
