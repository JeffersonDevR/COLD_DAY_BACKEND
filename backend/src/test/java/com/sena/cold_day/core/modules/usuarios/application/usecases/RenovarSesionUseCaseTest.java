package com.sena.cold_day.core.modules.usuarios.application.usecases;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sena.cold_day.core.modules.usuarios.domain.aggregates.Usuario;
import com.sena.cold_day.core.modules.usuarios.domain.exception.CredencialesInvalidasException;
import com.sena.cold_day.core.modules.usuarios.domain.repository.RefreshTokenRepository;
import com.sena.cold_day.core.modules.usuarios.domain.repository.UsuarioRepository;
import com.sena.cold_day.core.modules.usuarios.domain.services.RolesDePerfilPort;
import com.sena.cold_day.core.modules.usuarios.domain.services.TokenGeneratorPort;
import com.sena.cold_day.core.modules.usuarios.domain.services.TokenIssuer;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.Rol;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.SesionRefresco;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.Token;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;

class RenovarSesionUseCaseTest {

    private static final UsuarioId USUARIO = new UsuarioId(7L);
    private static final Instant T0 = Instant.parse("2026-12-09T12:00:00Z");

    /** Repositorio en memoria con la semantica atomica de marcarUsado. */
    static class Memoria implements RefreshTokenRepository {
        final List<SesionRefresco> filas = new ArrayList<>();
        long seq = 0;

        @Override
        public SesionRefresco guardar(SesionRefresco s) {
            SesionRefresco g = new SesionRefresco(++seq, s.usuarioId(), s.tokenHash(), s.familia(), s.tokenVersion(),
                    s.creadoEn(), s.expiraEn(), s.usadoEn(), s.revocado());
            filas.add(g);
            return g;
        }

        @Override
        public Optional<SesionRefresco> buscarPorHash(String h) {
            return filas.stream().filter(f -> f.tokenHash().equals(h)).findFirst();
        }

        @Override
        public boolean marcarUsado(Long id, Instant ahora) {
            for (int i = 0; i < filas.size(); i++) {
                SesionRefresco f = filas.get(i);
                if (f.id().equals(id) && f.usadoEn() == null && !f.revocado()) {
                    filas.set(i, new SesionRefresco(f.id(), f.usuarioId(), f.tokenHash(), f.familia(),
                            f.tokenVersion(), f.creadoEn(), f.expiraEn(), ahora, f.revocado()));
                    return true;
                }
            }
            return false;
        }

        @Override
        public void revocarFamilia(String familia) {
            filas.replaceAll(f -> f.familia().equals(familia) ? new SesionRefresco(f.id(), f.usuarioId(),
                    f.tokenHash(), f.familia(), f.tokenVersion(), f.creadoEn(), f.expiraEn(), f.usadoEn(), true) : f);
        }

        @Override
        public void revocarPorUsuario(Long usuarioId, Instant ahora) {
            filas.replaceAll(f -> f.usuarioId().equals(usuarioId) && !f.revocado()
                    ? new SesionRefresco(f.id(), f.usuarioId(), f.tokenHash(), f.familia(), f.tokenVersion(),
                            f.creadoEn(), f.expiraEn(), f.usadoEn() != null ? f.usadoEn() : ahora, true)
                    : f);
        }

        @Override
        public void eliminarExpirados(Instant ahora) {
            filas.removeIf(f -> f.expiraEn().isBefore(ahora));
        }
    }

    private Memoria repo;
    private Clock[] reloj;
    private Usuario usuario;
    private EmitirRefreshTokenUseCase emitir;
    private RenovarSesionUseCase renovar;
    private int contador;

    @BeforeEach
    void preparar() {
        repo = new Memoria();
        reloj = new Clock[] { Clock.fixed(T0, ZoneOffset.UTC) };
        Clock clock = new Clock() {
            @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
            @Override public Clock withZone(java.time.ZoneId z) { return this; }
            @Override public Instant instant() { return reloj[0].instant(); }
        };
        TokenGeneratorPort gen = new TokenGeneratorPort() {
            @Override public String generar() { return "tok-" + (++contador); }
            @Override public String hash(String t) { return "h:" + t; }
        };
        usuario = mock(Usuario.class);
        when(usuario.getUsuarioId()).thenReturn(USUARIO);
        when(usuario.getNombre()).thenReturn("Ana");
        when(usuario.getRol()).thenReturn(Rol.TECNICO);
        when(usuario.isActivo()).thenReturn(true);
        when(usuario.getTokenVersion()).thenReturn(3);
        UsuarioRepository usuarios = mock(UsuarioRepository.class);
        when(usuarios.buscarPorId(USUARIO)).thenAnswer(i -> Optional.of(usuario));
        RolesDePerfilPort roles = mock(RolesDePerfilPort.class);
        when(roles.resolver(any(), any())).thenReturn(Set.of(Rol.TECNICO));
        TokenIssuer issuer = mock(TokenIssuer.class);
        when(issuer.emitir(any(), any(), any(), any(), org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(Token.de("jwt-nuevo", T0.plusSeconds(3600)));
        emitir = new EmitirRefreshTokenUseCase(repo, gen, clock, Duration.ofDays(30).toMillis());
        renovar = new RenovarSesionUseCase(repo, usuarios, roles, issuer, gen, emitir, clock);
    }

    @Test
    void rotaElTokenYEntregaJwtNuevo() {
        String r1 = emitir.nuevaSesion(USUARIO, 3);

        var res = renovar.renovar(r1);

        assertThat(res.token()).isEqualTo("jwt-nuevo");
        assertThat(res.refreshToken()).isNotBlank().isNotEqualTo(r1);
        // el nuevo refresh funciona y mantiene la familia
        assertThat(renovar.renovar(res.refreshToken()).refreshToken()).isNotBlank();
        assertThat(repo.filas.stream().map(SesionRefresco::familia).distinct()).hasSize(1);
    }

    @Test
    void reusoTardioDeUnTokenYaUsadoRevocaLaFamilia() {
        String r1 = emitir.nuevaSesion(USUARIO, 3);
        String r2 = renovar.renovar(r1).refreshToken();

        reloj[0] = Clock.fixed(T0.plusSeconds(60), ZoneOffset.UTC);
        assertThatThrownBy(() -> renovar.renovar(r1)).isInstanceOf(CredencialesInvalidasException.class);

        // el robo queda neutralizado: tampoco sirve el token vigente de la misma familia
        assertThatThrownBy(() -> renovar.renovar(r2)).isInstanceOf(CredencialesInvalidasException.class);
    }

    @Test
    void reintentoDentroDeLaGraciaSeRechazaSinRevocarLaFamilia() {
        String r1 = emitir.nuevaSesion(USUARIO, 3);
        String r2 = renovar.renovar(r1).refreshToken();

        reloj[0] = Clock.fixed(T0.plusSeconds(3), ZoneOffset.UTC);
        assertThatThrownBy(() -> renovar.renovar(r1)).isInstanceOf(CredencialesInvalidasException.class);

        assertThat(renovar.renovar(r2).refreshToken()).isNotBlank();
    }

    @Test
    void tokenExpiradoOdesconocidoSeRechaza() {
        String r1 = emitir.nuevaSesion(USUARIO, 3);
        reloj[0] = Clock.fixed(T0.plus(Duration.ofDays(31)), ZoneOffset.UTC);

        assertThatThrownBy(() -> renovar.renovar(r1)).isInstanceOf(CredencialesInvalidasException.class);
        assertThatThrownBy(() -> renovar.renovar("no-existe")).isInstanceOf(CredencialesInvalidasException.class);
        assertThatThrownBy(() -> renovar.renovar(" ")).isInstanceOf(CredencialesInvalidasException.class);
    }

    @Test
    void cambioDeContrasenaOCuentaInactivaInvalidanLaSesion() {
        String r1 = emitir.nuevaSesion(USUARIO, 3);
        when(usuario.getTokenVersion()).thenReturn(4); // la contrasena cambio

        assertThatThrownBy(() -> renovar.renovar(r1)).isInstanceOf(CredencialesInvalidasException.class);

        when(usuario.getTokenVersion()).thenReturn(3);
        String r2 = emitir.nuevaSesion(USUARIO, 3);
        when(usuario.isActivo()).thenReturn(false);
        assertThatThrownBy(() -> renovar.renovar(r2)).isInstanceOf(CredencialesInvalidasException.class);
    }
}
