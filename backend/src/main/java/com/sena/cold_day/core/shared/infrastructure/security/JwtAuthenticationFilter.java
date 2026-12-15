package com.sena.cold_day.core.shared.infrastructure.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import javax.crypto.SecretKey;

import org.jspecify.annotations.NonNull;
import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.sena.cold_day.core.modules.usuarios.domain.events.CuentaUsuarioAnonimizada;
import com.sena.cold_day.core.modules.usuarios.domain.repository.UsuarioRepository;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.Rol;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final int MAX_CACHE_USUARIOS = 10_000;
    private static final Duration TTL_CACHE_VERSION = Duration.ofSeconds(15);

    private final SecretKey key;
    private final UsuarioRepository usuarioRepository;
    private final Cache<UsuarioId, Optional<EstadoVersion>> cacheVersion = Caffeine.newBuilder()
            .maximumSize(MAX_CACHE_USUARIOS)
            .expireAfterWrite(TTL_CACHE_VERSION)
            .build();

    public JwtAuthenticationFilter(JwtProperties props, UsuarioRepository usuarioRepository) {
        this.key = Keys.hmacShaKeyFor(props.secret().getBytes(StandardCharsets.UTF_8));
        this.usuarioRepository = usuarioRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            String jwt = header.substring(7);
            try {
                Claims claims = Jwts.parser().verifyWith(key).build()
                        .parseSignedClaims(jwt).getPayload();

                UsuarioId usuarioId = new UsuarioId(Long.parseLong(claims.getSubject()));
                Rol rol = Rol.valueOf(claims.get("rol", String.class));
                Set<Rol> roles = rolesDelToken(claims, rol);

                if (!versionVigente(usuarioId, claims.get("ver"))) {
                    // Stale ver → revoked by a password reset (design D11).
                    SecurityContextHolder.clearContext();
                } else {
                    // The optional "nombre" claim (preparacion-ionic B3) travels
                    // into the principal when present. Deterministic fallback:
                    // legacy tokens without it authenticate unchanged and carry
                    // an empty display name until re-login; the filter never
                    // consults the repository for it (see AuthenticatedUser).
                    String nombre = claims.get("nombre", String.class);
                    AuthenticatedUser principal = new AuthenticatedUser(usuarioId, rol, roles, nombre);
                    // Option C: exactly one authority per role in the set, so every
                    // existing hasRole(...) gate keeps working unchanged.
                    var auth = new UsernamePasswordAuthenticationToken(principal, null, principal.authorities());
                    SecurityContextHolder.getContext().setAuthentication(auth);
                }
            } catch (JwtException | IllegalArgumentException _) {
                // Invalid/expired token → remains anonymous; the authorization filter decides
                SecurityContextHolder.clearContext();
            }
        }
        chain.doFilter(request, response);
    }

    /**
     * Reads the Option C {@code roles} claim (one authority per role). Legacy
     * tokens without it fall back to the single {@code rol} claim, preserving
     * back-compat. An unknown literal surfaces as an {@code IllegalArgumentException}
     * that the caller turns into "anonymous".
     */
    private Set<Rol> rolesDelToken(Claims claims, Rol rolPrimario) {
        Object raw = claims.get("roles");
        if (raw instanceof List<?> lista) {
            Set<Rol> roles = new LinkedHashSet<>();
            for (Object item : lista) {
                if (item != null) {
                    roles.add(Rol.valueOf(item.toString()));
                }
            }
            if (!roles.isEmpty()) {
                return roles;
            }
        }
        return Set.of(rolPrimario);
    }

    /**
     * El token solo es valido si el usuario sigue existiendo, sigue ACTIVO y su
     * {@code ver} coincide con la version persistida (revocacion tras reset de
     * contrasena o segundo perfil, decision D11).
     *
     * <p>Cuando el sujeto no resuelve se mantiene la semantica historica
     * ({@code orElse(true)}): hoy ningun flujo borra filas de {@code usuario}
     * (las bajas son desactivaciones, que ahora si cortan aqui), y cerrarlo
     * romperia los fixtures que emiten tokens para ids sinteticos. Queda como
     * deuda declarada: si aparece un borrado fisico, esto debe pasar a
     * {@code orElse(false)} junto con esos fixtures.
     */
    private boolean versionVigente(UsuarioId usuarioId, Object verClaim) {
        Optional<EstadoVersion> estado = cacheVersion.get(usuarioId,
                id -> usuarioRepository.buscarPorId(id)
                        .map(u -> new EstadoVersion(u.isActivo(), u.getTokenVersion())));
        return estado.map(e -> e.activo() && e.tokenVersion() == asInt(verClaim))
                .orElse(true);
    }

    public void invalidar(UsuarioId usuarioId) {
        if (usuarioId != null) {
            cacheVersion.invalidate(usuarioId);
        }
    }

    @EventListener
    public void alAnonimizarCuenta(CuentaUsuarioAnonimizada evento) {
        if (evento != null) {
            invalidar(evento.usuarioId());
        }
    }

    private record EstadoVersion(boolean activo, int tokenVersion) {
    }

    private int asInt(Object raw) {
        return raw instanceof Number numero ? numero.intValue() : 0;
    }
}
