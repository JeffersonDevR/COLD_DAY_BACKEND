package com.sena.cold_day.core.modules.usuarios.application.usecases;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sena.cold_day.core.modules.usuarios.domain.repository.RefreshTokenRepository;
import com.sena.cold_day.core.modules.usuarios.domain.services.TokenGeneratorPort;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.SesionRefresco;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;

/**
 * Emite un refresh token opaco (el valor solo viaja una vez; en BD queda su hash). Un login
 * abre una familia nueva; una rotacion continua la familia del token que reemplaza.
 */
@Service
public class EmitirRefreshTokenUseCase {

    private final RefreshTokenRepository repository;
    private final TokenGeneratorPort generador;
    private final Clock clock;
    private final Duration vigencia;

    public EmitirRefreshTokenUseCase(RefreshTokenRepository repository, TokenGeneratorPort generador, Clock clock,
            @Value("${app.jwt.refresh-expiracion-ms:2592000000}") long vigenciaMs) {
        this.repository = repository;
        this.generador = generador;
        this.clock = clock;
        this.vigencia = Duration.ofMillis(vigenciaMs);
    }

    @Transactional
    public String nuevaSesion(UsuarioId usuarioId, int tokenVersion) {
        repository.eliminarExpirados(clock.instant());
        return emitir(usuarioId, tokenVersion, UUID.randomUUID().toString());
    }

    @Transactional
    public String rotar(UsuarioId usuarioId, int tokenVersion, String familia) {
        return emitir(usuarioId, tokenVersion, familia);
    }

    private String emitir(UsuarioId usuarioId, int tokenVersion, String familia) {
        String valor = generador.generar();
        Instant ahora = clock.instant();
        repository.guardar(new SesionRefresco(null, usuarioId, generador.hash(valor), familia, tokenVersion, ahora,
                ahora.plus(vigencia), null, false));
        return valor;
    }
}
