package com.sena.cold_day.core.modules.legal.domain.exception;

import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.Rol;

public class RolLegalInvalidoException extends RuntimeException {

    public RolLegalInvalidoException(Rol rol) {
        super("El rol " + (rol == null ? "null" : rol.name()) + " no tiene documentos legales configurados");
    }
}
