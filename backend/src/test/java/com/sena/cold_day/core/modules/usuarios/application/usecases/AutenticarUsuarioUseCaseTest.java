package com.sena.cold_day.core.modules.usuarios.application.usecases;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.sena.cold_day.core.modules.usuarios.application.dto.TokenResponse;
import com.sena.cold_day.core.modules.usuarios.domain.aggregates.Usuario;
import com.sena.cold_day.core.modules.usuarios.domain.exception.CredencialesInvalidasException;
import com.sena.cold_day.core.modules.usuarios.domain.repository.UsuarioRepository;
import com.sena.cold_day.core.modules.usuarios.domain.services.PasswordEncoderPort;
import com.sena.cold_day.core.modules.usuarios.domain.services.RolesDePerfilPort;
import com.sena.cold_day.core.modules.usuarios.domain.services.TokenIssuer;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.Rol;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.Token;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;

@ExtendWith(MockitoExtension.class)
class AutenticarUsuarioUseCaseTest {

    @Mock UsuarioRepository usuarioRepository;
    @Mock PasswordEncoderPort passwordEncoder;
    @Mock TokenIssuer tokenIssuer;
    @Mock RolesDePerfilPort rolesDePerfil;
    @Mock EmitirRefreshTokenUseCase emitirRefresh;
    @InjectMocks AutenticarUsuarioUseCase autenticar;

    private Usuario usuario() {
        return Usuario.reconstituir(10L, "Ana", "ana@example.com", "hash", null, null, Rol.TECNICO,
                Instant.now(), false, true, 0);
    }

    @Test
    void onlyValidCredentialsReachTheTokenIssuer() {
        when(usuarioRepository.buscarPorCorreo("ana@example.com")).thenReturn(java.util.Optional.of(usuario()));
        when(passwordEncoder.matches("secreto", "hash")).thenReturn(true);
        when(rolesDePerfil.resolver(new UsuarioId(10L), Rol.TECNICO)).thenReturn(Set.of(Rol.TECNICO));
        when(tokenIssuer.emitir(new UsuarioId(10L), "Ana", Set.of(Rol.TECNICO), Rol.TECNICO, 0))
                .thenReturn(Token.de("jwt", Instant.now().plusSeconds(60)));
        when(emitirRefresh.nuevaSesion(new UsuarioId(10L), 0)).thenReturn("refresh-1");

        TokenResponse response = autenticar.autenticar("ana@example.com", "secreto");

        assertThat(response.token()).isEqualTo("jwt");
        assertThat(response.refreshToken()).isEqualTo("refresh-1");
        assertThat(response.rol()).isEqualTo("TECNICO");
        assertThat(response.roles()).containsExactly(Rol.TECNICO);
        assertThat(response.expiracion()).isNotNull();
        verify(tokenIssuer).emitir(new UsuarioId(10L), "Ana", Set.of(Rol.TECNICO), Rol.TECNICO, 0);
    }

    @Test
    void theDerivedSetTravelsIntoTokensAndResponse() {
        when(usuarioRepository.buscarPorCorreo("ana@example.com")).thenReturn(java.util.Optional.of(usuario()));
        when(passwordEncoder.matches("secreto", "hash")).thenReturn(true);
        when(rolesDePerfil.resolver(new UsuarioId(10L), Rol.TECNICO))
                .thenReturn(Set.of(Rol.TECNICO, Rol.CLIENTE));
        when(tokenIssuer.emitir(new UsuarioId(10L), "Ana", Set.of(Rol.TECNICO, Rol.CLIENTE), Rol.TECNICO, 0))
                .thenReturn(Token.de("jwt", Instant.now().plusSeconds(60)));

        TokenResponse response = autenticar.autenticar("ana@example.com", "secreto");

        assertThat(response.roles()).containsExactlyInAnyOrder(Rol.TECNICO, Rol.CLIENTE);
        verify(tokenIssuer).emitir(new UsuarioId(10L), "Ana", Set.of(Rol.TECNICO, Rol.CLIENTE), Rol.TECNICO, 0);
    }

    @Test
    void badPasswordNeverIssuesAToken() {
        when(usuarioRepository.buscarPorCorreo("ana@example.com")).thenReturn(Optional.of(usuario()));
        when(passwordEncoder.matches("mal", "hash")).thenReturn(false);

        assertThatThrownBy(() -> autenticar.autenticar("ana@example.com", "mal"))
                .isInstanceOf(CredencialesInvalidasException.class);
        verify(tokenIssuer, never()).emitir(any(), any(), any(), any(), anyInt());
    }

    @Test
    void unknownCorreoLooksLikeInvalidCredentialsNot404() {
        when(usuarioRepository.buscarPorCorreo("na@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> autenticar.autenticar("na@example.com", "secreto"))
                .isInstanceOf(CredencialesInvalidasException.class);
        verify(tokenIssuer, never()).emitir(any(), any(), any(), any(), anyInt());
    }

    /**
     * Una cuenta desactivada no puede autenticarse aunque la contrasena sea
     * correcta, y el error es el mismo que con una clave mala (no revela el
     * estado de la cuenta).
     */
    @Test
    void inactiveAccountNeverIssuesAToken() {
        Usuario inactivo = Usuario.reconstituir(10L, "Ana", "ana@example.com", "hash", null, null, Rol.TECNICO,
                Instant.now(), false, false, 0);
        when(usuarioRepository.buscarPorCorreo("ana@example.com")).thenReturn(Optional.of(inactivo));
        when(passwordEncoder.matches("secreto", "hash")).thenReturn(true);

        assertThatThrownBy(() -> autenticar.autenticar("ana@example.com", "secreto"))
                .isInstanceOf(CredencialesInvalidasException.class);
        verify(tokenIssuer, never()).emitir(any(), any(), any(), any(), anyInt());
    }

    /**
     * Diez fallos sobre el mismo correo bloquean la cuenta una ventana, aunque
     * despues llegue la contrasena correcta. Es el cupo por cuenta que el filtro
     * por IP no puede dar (se esquiva con proxies).
     */
    @Test
    void diezFallosBloqueanLaCuentaAunqueLuegoLlegueLaClaveCorrecta() {
        when(usuarioRepository.buscarPorCorreo("ana@example.com")).thenReturn(Optional.of(usuario()));
        when(passwordEncoder.matches("mal", "hash")).thenReturn(false);

        for (int intento = 1; intento <= 10; intento++) {
            assertThatThrownBy(() -> autenticar.autenticar("ana@example.com", "mal"))
                    .isInstanceOf(CredencialesInvalidasException.class);
        }

        // La clave correcta ya no sirve: la cuenta esta bloqueada.
        assertThatThrownBy(() -> autenticar.autenticar("ana@example.com", "secreto"))
                .isInstanceOf(CredencialesInvalidasException.class);
        verify(tokenIssuer, never()).emitir(any(), any(), any(), any(), anyInt());
    }
}
