package com.sena.cold_day.core.modules.usuarios.domain.services;

import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;

public interface EliminacionCuentaGuardPort {

    void validarSinOperacionesActivas(UsuarioId usuarioId);

    void anonimizarPerfiles(UsuarioId usuarioId, String shortUuid);
}
