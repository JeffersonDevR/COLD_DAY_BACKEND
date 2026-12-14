package com.sena.cold_day.core.shared.infrastructure.security;

import java.io.IOException;
import java.time.Duration;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import org.jspecify.annotations.NonNull;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Evita duplicados en reintentos de red movil sobre endpoints criticos de
 * creacion ({@code POST /api/v1/ot} y {@code POST /api/v1/ot/{id}/insumos})
 * cuando el cliente envia el header {@code Idempotency-Key}.
 */
@Component
public class IdempotencyKeyFilter extends OncePerRequestFilter {

    public static final String HEADER = "Idempotency-Key";
    public static final String REPLAY_HEADER = "X-Idempotency-Replayed";

    private static final int MAX_KEY_LEN = 128;
    private static final int MAX_ENTRIES = 10_000;
    private static final Duration TTL = Duration.ofMinutes(15);
    private static final Pattern TARGET_PATH = Pattern.compile("^/api/v1/ot(?:/[^/]+/insumos)?$");

    private final Cache<String, CachedResponse> cache = Caffeine.newBuilder()
            .maximumSize(MAX_ENTRIES)
            .expireAfterWrite(TTL)
            .build();
    private final Set<String> inFlight = ConcurrentHashMap.newKeySet();

    @Override
    protected void doFilterInternal(HttpServletRequest request, @NonNull HttpServletResponse response,
            @NonNull FilterChain chain) throws ServletException, IOException {
        if (!applies(request)) {
            chain.doFilter(request, response);
            return;
        }
        String rawKey = request.getHeader(HEADER);
        if (rawKey == null || rawKey.isBlank()) {
            chain.doFilter(request, response);
            return;
        }
        String key = rawKey.trim();
        if (key.length() > MAX_KEY_LEN) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST, "Idempotency-Key demasiado largo");
            return;
        }

        String scopedKey = actorKey(request) + "|" + request.getRequestURI() + "|" + key;
        CachedResponse cached = cache.getIfPresent(scopedKey);
        if (cached != null) {
            writeCached(response, cached);
            return;
        }

        if (!inFlight.add(scopedKey)) {
            response.sendError(HttpServletResponse.SC_CONFLICT, "Solicitud con la misma Idempotency-Key en curso");
            return;
        }

        ContentCachingResponseWrapper wrapper = new ContentCachingResponseWrapper(response);
        try {
            chain.doFilter(request, wrapper);
            int status = wrapper.getStatus();
            if (status >= 200 && status < 300) {
                cache.put(scopedKey, new CachedResponse(
                        status,
                        wrapper.getContentType(),
                        wrapper.getContentAsByteArray()));
            }
            wrapper.copyBodyToResponse();
        } finally {
            inFlight.remove(scopedKey);
        }
    }

    private static boolean applies(HttpServletRequest request) {
        return "POST".equalsIgnoreCase(request.getMethod())
                && TARGET_PATH.matcher(request.getRequestURI()).matches();
    }

    private static String actorKey(HttpServletRequest request) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthenticatedUser user) {
            return "u:" + user.usuarioId();
        }
        return "ip:" + request.getRemoteAddr();
    }

    private static void writeCached(HttpServletResponse response, CachedResponse cached) throws IOException {
        response.setStatus(cached.status());
        if (cached.contentType() != null) {
            response.setContentType(cached.contentType());
        }
        response.setHeader(REPLAY_HEADER, "true");
        if (cached.body().length > 0) {
            response.getOutputStream().write(cached.body());
        }
    }

    private record CachedResponse(int status, String contentType, byte[] body) {
    }
}
