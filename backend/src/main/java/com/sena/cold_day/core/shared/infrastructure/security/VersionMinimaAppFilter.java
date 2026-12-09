package com.sena.cold_day.core.shared.infrastructure.security;

import java.io.IOException;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.sena.cold_day.core.shared.errors.ApiError;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.ObjectMapper;

/**
 * Corta con {@code 426 Upgrade Required} a la app movil cuya compilacion es menor que
 * {@code app.min-build}. La app envia {@code X-App-Build} (el {@code versionCode} del
 * APK); los clientes sin ese header (web, herramientas) no se ven afectados. Con
 * {@code app.min-build=0} (default) el control esta apagado.
 *
 * <p>Existe porque un APK instalado no se actualiza solo: cuando un cambio de contrato
 * rompe a las versiones viejas, se sube {@code APP_MIN_BUILD} y esas instalaciones
 * reciben un mensaje claro en vez de errores sueltos.
 */
@Component
public class VersionMinimaAppFilter extends OncePerRequestFilter {

    static final String HEADER_BUILD = "X-App-Build";
    private static final Logger log = LoggerFactory.getLogger(VersionMinimaAppFilter.class);

    private final int minBuild;
    private final ObjectMapper objectMapper;

    public VersionMinimaAppFilter(@Value("${app.min-build:0}") int minBuild, ObjectMapper objectMapper) {
        this.minBuild = minBuild;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
            @NonNull FilterChain chain) throws ServletException, IOException {
        if (minBuild > 0 && compilacionObsoleta(request.getHeader(HEADER_BUILD))) {
            response.setStatus(426);
            response.setContentType("application/json");
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write(objectMapper.writeValueAsString(List.of(new ApiError(426,
                    "Esta version de la app ya no es compatible. Actualiza Cold Day para continuar.", List.of()))));
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean compilacionObsoleta(String cabecera) {
        if (cabecera == null || cabecera.isBlank()) {
            return false;
        }
        try {
            return Integer.parseInt(cabecera.trim()) < minBuild;
        } catch (NumberFormatException e) {
            log.debug("X-App-Build no numerico, se ignora");
            return false;
        }
    }
}
