package com.sena.cold_day.core.modules.legal.domain.exception;

import java.util.List;
import java.util.UUID;

public class ConsentimientoDesactualizadoException extends RuntimeException {

    private final List<UUID> documentosPendientesIds;

    public ConsentimientoDesactualizadoException(List<UUID> documentosPendientesIds) {
        super("Debes aceptar la version vigente de los documentos legales obligatorios");
        this.documentosPendientesIds = List.copyOf(documentosPendientesIds);
    }

    public List<UUID> getDocumentosPendientesIds() {
        return documentosPendientesIds;
    }
}
