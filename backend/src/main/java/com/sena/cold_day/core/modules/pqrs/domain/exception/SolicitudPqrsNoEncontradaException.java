package com.sena.cold_day.core.modules.pqrs.domain.exception;

public class SolicitudPqrsNoEncontradaException extends RuntimeException {

    public SolicitudPqrsNoEncontradaException(String numeroRadicado) {
        super("No existe una solicitud PQRS con radicado: " + numeroRadicado);
    }
}
