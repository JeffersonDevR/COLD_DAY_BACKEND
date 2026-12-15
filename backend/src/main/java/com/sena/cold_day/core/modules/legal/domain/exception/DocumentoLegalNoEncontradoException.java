package com.sena.cold_day.core.modules.legal.domain.exception;

import java.util.UUID;

public class DocumentoLegalNoEncontradoException extends RuntimeException {

    public DocumentoLegalNoEncontradoException(UUID id) {
        super("No existe un documento legal activo con id: " + id);
    }
}
