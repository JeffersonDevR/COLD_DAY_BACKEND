package com.sena.cold_day.core.modules.legal.domain.valueobjects;

import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.Rol;

public enum TipoDocumentoLegal {
    TERMINOS_CONDICIONES,
    POLITICA_PRIVACIDAD,
    CONTRATO_MANDATO_TECNICO,
    CONTRATO_MANDATO_PROVEEDOR,
    COMUNICACIONES_COMERCIALES;

    public boolean aplicaARol(Rol rol) {
        if (rol == null) {
            return false;
        }
        return switch (this) {
            case TERMINOS_CONDICIONES, POLITICA_PRIVACIDAD, COMUNICACIONES_COMERCIALES ->
                    rol == Rol.CLIENTE || rol == Rol.TECNICO || rol == Rol.PROVEEDOR;
            case CONTRATO_MANDATO_TECNICO -> rol == Rol.TECNICO;
            case CONTRATO_MANDATO_PROVEEDOR -> rol == Rol.PROVEEDOR;
        };
    }
}
