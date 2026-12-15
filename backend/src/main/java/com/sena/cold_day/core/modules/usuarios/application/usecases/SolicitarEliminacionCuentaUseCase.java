package com.sena.cold_day.core.modules.usuarios.application.usecases;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sena.cold_day.core.modules.usuarios.domain.aggregates.Usuario;
import com.sena.cold_day.core.modules.usuarios.domain.events.CuentaUsuarioAnonimizada;
import com.sena.cold_day.core.modules.usuarios.domain.exception.UsuarioNoEncontradoException;
import com.sena.cold_day.core.modules.usuarios.domain.repository.DispositivoPushRepository;
import com.sena.cold_day.core.modules.usuarios.domain.repository.RefreshTokenRepository;
import com.sena.cold_day.core.modules.usuarios.domain.repository.UsuarioRepository;
import com.sena.cold_day.core.modules.usuarios.domain.services.EliminacionCuentaGuardPort;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;

@Service
public class SolicitarEliminacionCuentaUseCase {

    private final UsuarioRepository usuarioRepository;
    private final EliminacionCuentaGuardPort eliminacionGuard;
    private final RefreshTokenRepository refreshTokenRepository;
    private final DispositivoPushRepository dispositivoPushRepository;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public SolicitarEliminacionCuentaUseCase(UsuarioRepository usuarioRepository,
            EliminacionCuentaGuardPort eliminacionGuard,
            RefreshTokenRepository refreshTokenRepository,
            DispositivoPushRepository dispositivoPushRepository,
            ApplicationEventPublisher events,
            Clock clock) {
        this.usuarioRepository = usuarioRepository;
        this.eliminacionGuard = eliminacionGuard;
        this.refreshTokenRepository = refreshTokenRepository;
        this.dispositivoPushRepository = dispositivoPushRepository;
        this.events = events;
        this.clock = clock;
    }

    @Transactional
    public void eliminar(UsuarioId usuarioId, boolean confirmado) {
        if (!confirmado) {
            throw new IllegalArgumentException("Debes confirmar explicitamente la eliminacion de tu cuenta");
        }
        Usuario usuario = usuarioRepository.buscarPorId(usuarioId)
                .orElseThrow(() -> new UsuarioNoEncontradoException("Usuario no encontrado"));

        eliminacionGuard.validarSinOperacionesActivas(usuarioId);

        Instant ahora = clock.instant();
        String fullUuid = UUID.randomUUID().toString();
        String shortUuid = fullUuid.substring(0, 8);

        usuario.anonimizar(ahora, shortUuid, fullUuid);
        usuarioRepository.save(usuario);
        eliminacionGuard.anonimizarPerfiles(usuarioId, shortUuid);

        refreshTokenRepository.revocarPorUsuario(usuarioId.valor(), ahora);
        dispositivoPushRepository.eliminarTodosPorUsuario(usuarioId.valor());

        events.publishEvent(new CuentaUsuarioAnonimizada(usuarioId, ahora));
    }
}
