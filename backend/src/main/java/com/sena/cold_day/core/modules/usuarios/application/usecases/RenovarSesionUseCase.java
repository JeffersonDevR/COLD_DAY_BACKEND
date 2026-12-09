package com.sena.cold_day.core.modules.usuarios.application.usecases;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sena.cold_day.core.modules.usuarios.application.dto.TokenResponse;
import com.sena.cold_day.core.modules.usuarios.domain.exception.CredencialesInvalidasException;
import com.sena.cold_day.core.modules.usuarios.domain.repository.RefreshTokenRepository;
import com.sena.cold_day.core.modules.usuarios.domain.repository.UsuarioRepository;
import com.sena.cold_day.core.modules.usuarios.domain.services.RolesDePerfilPort;
import com.sena.cold_day.core.modules.usuarios.domain.services.TokenGeneratorPort;
import com.sena.cold_day.core.modules.usuarios.domain.services.TokenIssuer;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.Rol;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.SesionRefresco;

/**
 * Canjea un refresh token por un JWT nuevo y un refresh nuevo (rotacion). Un token ya usado que
 * vuelve a presentarse indica robo o copia: se revoca toda su familia. Excepcion: si se reusa
 * dentro de {@link #GRACIA}, es casi seguro un reintento por respuesta perdida en red movil; se
 * rechaza sin revocar la familia.
 */
@Service
public class RenovarSesionUseCase {

    static final Duration GRACIA = Duration.ofSeconds(10);

    private final RefreshTokenRepository refreshTokens;
    private final UsuarioRepository usuarios;
    private final RolesDePerfilPort rolesDePerfil;
    private final TokenIssuer tokenIssuer;
    private final TokenGeneratorPort generador;
    private final EmitirRefreshTokenUseCase emitirRefresh;
    private final Clock clock;

    public RenovarSesionUseCase(RefreshTokenRepository refreshTokens, UsuarioRepository usuarios,
            RolesDePerfilPort rolesDePerfil, TokenIssuer tokenIssuer, TokenGeneratorPort generador,
            EmitirRefreshTokenUseCase emitirRefresh, Clock clock) {
        this.refreshTokens = refreshTokens;
        this.usuarios = usuarios;
        this.rolesDePerfil = rolesDePerfil;
        this.tokenIssuer = tokenIssuer;
        this.generador = generador;
        this.emitirRefresh = emitirRefresh;
        this.clock = clock;
    }

    // Las revocaciones deben persistir aunque se lance la excepcion de rechazo.
    @Transactional(noRollbackFor = CredencialesInvalidasException.class)
    public TokenResponse renovar(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new CredencialesInvalidasException();
        }
        Instant ahora = clock.instant();
        SesionRefresco sesion = refreshTokens.buscarPorHash(generador.hash(refreshToken.trim()))
                .orElseThrow(CredencialesInvalidasException::new);

        if (sesion.revocado() || !sesion.expiraEn().isAfter(ahora)) {
            throw new CredencialesInvalidasException();
        }
        if (sesion.usadoEn() != null) {
            if (sesion.usadoEn().plus(GRACIA).isBefore(ahora)) {
                refreshTokens.revocarFamilia(sesion.familia());
            }
            throw new CredencialesInvalidasException();
        }
        if (!refreshTokens.marcarUsado(sesion.id(), ahora)) {
            throw new CredencialesInvalidasException(); // carrera: otra peticion lo canjeo primero
        }

        var usuario = usuarios.buscarPorId(sesion.usuarioId()).orElse(null);
        if (usuario == null || !usuario.isActivo() || usuario.getTokenVersion() != sesion.tokenVersion()) {
            refreshTokens.revocarFamilia(sesion.familia());
            throw new CredencialesInvalidasException();
        }

        Set<Rol> roles = rolesDePerfil.resolver(usuario.getUsuarioId(), usuario.getRol());
        var jwt = tokenIssuer.emitir(usuario.getUsuarioId(), usuario.getNombre(), roles, usuario.getRol(),
                usuario.getTokenVersion());
        String nuevoRefresh = emitirRefresh.rotar(usuario.getUsuarioId(), usuario.getTokenVersion(),
                sesion.familia());
        return new TokenResponse(jwt.valor(), jwt.expiracion(), usuario.getRol().name(), List.copyOf(roles),
                nuevoRefresh);
    }
}
