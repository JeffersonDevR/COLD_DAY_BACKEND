package com.sena.cold_day.core.modules.usuarios.application.usecases;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import com.sena.cold_day.core.modules.usuarios.domain.aggregates.Usuario;
import com.sena.cold_day.core.modules.usuarios.domain.events.CuentaUsuarioAnonimizada;
import com.sena.cold_day.core.modules.usuarios.domain.exception.CuentaNoEliminableException;
import com.sena.cold_day.core.modules.usuarios.domain.repository.DispositivoPushRepository;
import com.sena.cold_day.core.modules.usuarios.domain.repository.RefreshTokenRepository;
import com.sena.cold_day.core.modules.usuarios.domain.repository.UsuarioRepository;
import com.sena.cold_day.core.modules.usuarios.domain.services.EliminacionCuentaGuardPort;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.Rol;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;

@ExtendWith(MockitoExtension.class)
class SolicitarEliminacionCuentaUseCaseTest {

    private static final Instant AHORA = Instant.parse("2026-12-15T16:00:00Z");
    private static final long UID = 77L;
    private static final UsuarioId USUARIO_ID = new UsuarioId(UID);

    @Mock
    private UsuarioRepository usuarioRepository;
    @Mock
    private EliminacionCuentaGuardPort eliminacionGuard;
    @Mock
    private RefreshTokenRepository refreshTokenRepository;
    @Mock
    private DispositivoPushRepository dispositivoPushRepository;
    @Mock
    private ApplicationEventPublisher events;

    private SolicitarEliminacionCuentaUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new SolicitarEliminacionCuentaUseCase(
                usuarioRepository,
                eliminacionGuard,
                refreshTokenRepository,
                dispositivoPushRepository,
                events,
                Clock.fixed(AHORA, ZoneOffset.UTC));
    }

    @Test
    void rechazaSiNoConfirmaExplicitamente() {
        assertThatThrownBy(() -> useCase.eliminar(USUARIO_ID, false))
                .isInstanceOf(IllegalArgumentException.class);
        verify(usuarioRepository, never()).buscarPorId(any());
    }

    @Test
    void bloqueaEliminacionSiHayOperacionesActivas() {
        Usuario usuario = usuarioActivo();
        when(usuarioRepository.buscarPorId(USUARIO_ID)).thenReturn(Optional.of(usuario));
        doThrow(new CuentaNoEliminableException("OT activa"))
                .when(eliminacionGuard).validarSinOperacionesActivas(USUARIO_ID);

        assertThatThrownBy(() -> useCase.eliminar(USUARIO_ID, true))
                .isInstanceOf(CuentaNoEliminableException.class);

        verify(usuarioRepository, never()).save(any());
        verify(refreshTokenRepository, never()).revocarPorUsuario(any(), any());
        verify(events, never()).publishEvent(any());
    }

    @Test
    void anonimizaUsuarioRevocaTokensYPublicaEvento() {
        Usuario usuario = usuarioActivo();
        when(usuarioRepository.buscarPorId(USUARIO_ID)).thenReturn(Optional.of(usuario));

        useCase.eliminar(USUARIO_ID, true);

        ArgumentCaptor<Usuario> usuarioCaptor = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarioRepository).save(usuarioCaptor.capture());
        Usuario guardado = usuarioCaptor.getValue();

        assertThat(guardado.getNombre()).startsWith("Usuario Eliminado #");
        assertThat(guardado.getCorreo()).startsWith("deleted_").endsWith("@anon.coldday.local");
        assertThat(guardado.getTelefono()).isNull();
        assertThat(guardado.getFotoUrl()).isNull();
        assertThat(guardado.isActivo()).isFalse();
        assertThat(guardado.getTokenVersion()).isEqualTo(1);
        assertThat(guardado.getFechaEliminacionUtc()).isEqualTo(AHORA);

        verify(eliminacionGuard).anonimizarPerfiles(any(), any());
        verify(refreshTokenRepository).revocarPorUsuario(UID, AHORA);
        verify(dispositivoPushRepository).eliminarTodosPorUsuario(UID);

        ArgumentCaptor<CuentaUsuarioAnonimizada> eventCaptor = ArgumentCaptor.forClass(CuentaUsuarioAnonimizada.class);
        verify(events).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().usuarioId()).isEqualTo(USUARIO_ID);
        assertThat(eventCaptor.getValue().fechaEliminacionUtc()).isEqualTo(AHORA);
    }

    private static Usuario usuarioActivo() {
        return Usuario.reconstituir(
                UID, "Carlos Perez", "carlos@coldday.com.co", "$2a$12$hash",
                "3001234567", "https://cdn/foto.jpg", Rol.CLIENTE,
                AHORA.minusSeconds(3600), true, true, 0, null);
    }
}
