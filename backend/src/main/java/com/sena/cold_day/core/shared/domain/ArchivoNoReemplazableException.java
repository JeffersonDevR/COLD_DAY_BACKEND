package com.sena.cold_day.core.shared.domain;

/** El archivo ya no se puede reemplazar por el estado de la cuenta o del comprobante: 409. */
public class ArchivoNoReemplazableException extends RuntimeException {
    public ArchivoNoReemplazableException(String mensajeUsuario) {
        super(mensajeUsuario);
    }
}
