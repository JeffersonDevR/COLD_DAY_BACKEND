package com.sena.cold_day.core.modules.usuarios.domain.events;

import java.time.Instant;

import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;

public record CuentaUsuarioAnonimizada(UsuarioId usuarioId, Instant fechaEliminacionUtc) {
}
