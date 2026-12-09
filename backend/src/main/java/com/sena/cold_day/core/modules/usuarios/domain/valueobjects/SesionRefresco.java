package com.sena.cold_day.core.modules.usuarios.domain.valueobjects;

import java.time.Instant;

/** Refresh token persistido (solo su hash): estado necesario para rotarlo o rechazarlo. */
public record SesionRefresco(Long id, UsuarioId usuarioId, String tokenHash, String familia, int tokenVersion,
        Instant creadoEn, Instant expiraEn, Instant usadoEn, boolean revocado) {

    public boolean vigente(Instant ahora) {
        return !revocado && usadoEn == null && expiraEn.isAfter(ahora);
    }
}
