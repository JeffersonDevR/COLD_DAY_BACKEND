package com.sena.cold_day.core.shared.domain;

/** El bucket respondio con error; el detalle tecnico solo va al log del operador. */
public class AlmacenFallidoException extends RuntimeException {
    public AlmacenFallidoException(Throwable causa) {
        super("No pudimos acceder al almacenamiento de archivos", causa);
    }
}
