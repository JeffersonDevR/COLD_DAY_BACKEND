package com.sena.cold_day.core.shared.domain;

/** Archivo rechazado antes de llegar al bucket; el mensaje esta pensado para el usuario. */
public class ArchivoInvalidoException extends RuntimeException {
    public ArchivoInvalidoException(String mensajeUsuario) {
        super(mensajeUsuario);
    }
}
