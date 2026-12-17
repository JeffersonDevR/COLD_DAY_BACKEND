package com.sena.cold_day.core.shared.infrastructure.security;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.Permiso;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity // habilita @PreAuthorize en los controllers
@EnableConfigurationProperties({ JwtProperties.class, CorsProperties.class, RateLimitProperties.class })
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtFilter;
    private final Optional<DevAuthBypassFilter> devBypassFilter;
    private final RateLimitFilter rateLimitFilter;

    public SecurityConfig(JwtAuthenticationFilter jwtFilter, Optional<DevAuthBypassFilter> devBypassFilter,
            RateLimitFilter rateLimitFilter) {
        this.jwtFilter = jwtFilter;
        this.devBypassFilter = devBypassFilter;
        this.rateLimitFilter = rateLimitFilter;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http,
            tools.jackson.databind.ObjectMapper objectMapper) {
        try {
            http
                    // Stateless JWT API sin cookies ni sesiones: CSRF no aplica.
                    // Seguro deshabilitarlo aqui porque la autenticacion viaja en
                    // el header Authorization Bearer y SessionCreationPolicy.STATELESS.
                    .csrf(AbstractHttpConfigurer::disable) // NOSONAR: API stateless con JWT en header Authorization, sin cookies de sesion que proteger.
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // Usa el bean CorsConfigurationSource; responde el preflight OPTIONS
                // antes de exigir JWT.
                .cors(Customizer.withDefaults())
                .authorizeHttpRequests(auth -> auth
                        // Preserve the original API status/body when Spring forwards a
                        // handled 404 (e.g. a technician has not reported a location yet)
                        // through the servlet ERROR dispatcher. Requiring a JWT again on
                        // that internal dispatch turns the expected 404 into a misleading 401.
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        // Health check publico para la plataforma de despliegue (Railway).
                        .requestMatchers("/actuator/health", "/actuator/health/**")
                        .permitAll()
                        // Metricas operativas (Hikari, JVM, HTTP): solo administradores.
                        .requestMatchers("/actuator/**").hasRole("ADMINISTRADOR")
                        .requestMatchers("/swagger-ui.html","/swagger-ui/**", "/v3/api-docs/**")
                        .permitAll()
                        // Map view configuration: the map loader reads it before
                        // the user signs in (login and registration show a map)
                        // and it carries no personal data, only the center, the
                        // metropolitan bounds, the zoom and the radius ladder.
                        // The server key never leaves the backend; only the
                        // browser key (restricted by HTTP referrer) is served.
                        .requestMatchers(HttpMethod.GET, "/api/v1/config/maps").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/legal/documentos-vigentes").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/pqrs").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/pqrs/*").permitAll()
                        // Registro publico: cada uno crea su propia cuenta, ninguno
                        // alcanza datos de terceros. El rol SIEMPRE lo deriva el
                        // servidor (Rol.TECNICO / CLIENTE / PROVEEDOR dentro del
                        // caso de uso); ningun request acepta un "rol" del cuerpo.
                        // POST /api/v1/proveedores es el mismo patron: el proveedor se
                        // nace PENDIENTE y exigirValidado() sigue cerrando el paso
                        // a insumos hasta que un administrador lo apruebe.
                        .requestMatchers(HttpMethod.POST, "/api/v1/usuarios", "/api/v1/usuarios/login",
                                "/api/v1/usuarios/recuperar-contrasena", "/api/v1/usuarios/reset-contrasena",
                                "/api/v1/usuarios/refresh",
                                "/api/v1/tecnicos", "/api/v1/clientes", "/api/v1/proveedores",
                                "/api/v1/pagos/webhook", "/api/v1/pagos/webhook/wompi").permitAll()
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/tecnicos/*/validacion")
                        .hasAuthority(Permiso.VALIDAR_DOCUMENTACION.name())
                        // Admin activity stream: same ticket-based contract as
                        // the other EventSource channels. The ticket proves
                        // identity AND carries the roles, so the ADMINISTRADOR
                        // check lives in the controller (the JWT filter cannot
                        // see a ticket). This rule MUST stay before
                        // /api/v1/admin/** so the broad admin rule does not reject
                        // the stream; every other /api/v1/admin path stays
                        // admin-only.
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/stream").permitAll()
                        // Rutas del panel compartidas con otros roles internos: van
                        // antes de la regla general, que sigue siendo solo administrador.
                        .requestMatchers(HttpMethod.GET, "/api/v1/admin/metricas", "/api/v1/admin/ot")
                        .hasAuthority(Permiso.VER_OPERACION.name())
                        .requestMatchers("/api/v1/admin/liquidaciones", "/api/v1/admin/liquidaciones/**")
                        .hasAuthority(Permiso.GESTIONAR_CONSIGNACIONES.name())
                        .requestMatchers("/api/v1/admin/disputas", "/api/v1/admin/disputas/**")
                        .hasAuthority(Permiso.GESTIONAR_DISPUTAS.name())
                        .requestMatchers("/api/v1/admin/cuentas", "/api/v1/admin/cuentas/**")
                        .hasAuthority(Permiso.GESTIONAR_CUENTAS.name())
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMINISTRADOR")
                        // SSE stream: EventSource cannot send the Authorization
                        // header, so this single path is opened and authenticated
                        // by a single-use ticket query parameter instead of the
                        // JWT filter. It is the narrowest possible rule: the
                        // ticket endpoint (/api/v1/sse/ticket) stays behind
                        // anyRequest().authenticated(), and no other /api/v1/ot or
                        // /api/v1/sse path is widened.
                        .requestMatchers(HttpMethod.GET, "/api/v1/ot/*/stream").permitAll()
                        // Same contract for the technician offer stream: it is
                        // opened by ticket, and the ticket proves identity before
                        // the technician profile is resolved. Without this rule
                        // the EventSource request would be rejected by the JWT
                        // filter, which cannot see the ticket. The sibling
                        // /api/v1/tecnicos/me/ofertas read endpoint stays
                        // authenticated.
                        .requestMatchers(HttpMethod.GET, "/api/v1/tecnicos/me/ofertas/stream").permitAll()
                        .anyRequest().authenticated())
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class)
                // Rate limit de los 4 endpoints publicos de auth: va antes del
                // JWT porque son permitAll y no hay autenticacion que evaluar,
                // y es exactamente donde el cupo debe cortar la peticion. Es un
                // bean @Component ademas de estar en la cadena; OncePerRequestFilter
                // evita que el auto-registro del contenedor lo ejecute dos veces.
                .addFilterBefore(rateLimitFilter, JwtAuthenticationFilter.class)
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(noAutenticado(objectMapper))
                        .accessDeniedHandler(sinPermiso(objectMapper)));
            // Solo dev local (app.security.dev-bypass.enabled): va despues del JWT para que
            // un token valido siempre tenga prioridad.
            devBypassFilter.ifPresent(f -> http.addFilterAfter(f, JwtAuthenticationFilter.class));
            return http.build();
        } catch (Exception ex) {
            throw new IllegalStateException("No se pudo construir la cadena de filtros de seguridad", ex);
        }
    }

    /**
     * CORS solo para los origenes configurados (app.cors.allowed-origins). La
     * autenticacion viaja en el header Authorization (sin cookies), por eso no
     * se habilitan credenciales. La coincidencia es exacta por origen completo,
     * tambien para esquemas nativos como capacitor://localhost o
     * https://localhost (WebView de Capacitor); nunca se acepta un comodin.
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource(CorsProperties props) {
        CorsConfiguration cfg = new CorsConfiguration();
        cfg.setAllowedOrigins(props.allowedOrigins());
        cfg.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cfg.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "X-App-Build"));
        cfg.setAllowCredentials(false);
        cfg.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cfg);
        return source;
    }

    private AuthenticationEntryPoint noAutenticado(tools.jackson.databind.ObjectMapper objectMapper) {
        return (HttpServletRequest req, HttpServletResponse res, AuthenticationException ex) ->
                escribirApiError(res, 401, "No autenticado", objectMapper);
    }

    private AccessDeniedHandler sinPermiso(tools.jackson.databind.ObjectMapper objectMapper) {
        return (HttpServletRequest req, HttpServletResponse res, AccessDeniedException ex) ->
                escribirApiError(res, 403, "No tiene permisos para esta operacion", objectMapper);
    }

    /** Reuses the canonical ApiError payload shape of core/shared/errors. */
    private void escribirApiError(HttpServletResponse res, int status, String mensaje,
            tools.jackson.databind.ObjectMapper objectMapper) throws IOException {
        res.setStatus(status);
        res.setContentType("application/json");
        res.getWriter().write(objectMapper.writeValueAsString(
                List.of(new com.sena.cold_day.core.shared.errors.ApiError(status, mensaje, List.of()))));
    }
}
