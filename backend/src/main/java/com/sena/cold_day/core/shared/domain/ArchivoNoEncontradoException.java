package com.sena.cold_day.core.shared.domain;

/** El documento/comprobante no existe, no es del usuario o no tiene archivo: 404. */
public class ArchivoNoEncontradoException extends RuntimeException {
    public ArchivoNoEncontradoException(String mensajeUsuario) {
        super(mensajeUsuario);
    }
}
