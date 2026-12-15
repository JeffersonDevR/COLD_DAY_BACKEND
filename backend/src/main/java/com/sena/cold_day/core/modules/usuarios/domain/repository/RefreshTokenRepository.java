package com.sena.cold_day.core.modules.usuarios.domain.repository;

import java.time.Instant;
import java.util.Optional;

import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.SesionRefresco;

public interface RefreshTokenRepository {

    SesionRefresco guardar(SesionRefresco sesion);

    Optional<SesionRefresco> buscarPorHash(String tokenHash);

    /** Marca como usado de forma atomica; false si otro request ya lo uso (carrera). */
    boolean marcarUsado(Long id, Instant ahora);

    void revocarFamilia(String familia);

    void revocarPorUsuario(Long usuarioId, Instant ahora);

    void eliminarExpirados(Instant ahora);
}
