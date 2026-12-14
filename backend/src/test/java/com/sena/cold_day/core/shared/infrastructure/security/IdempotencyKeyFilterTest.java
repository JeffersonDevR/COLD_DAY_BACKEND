package com.sena.cold_day.core.shared.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.Rol;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;

import jakarta.servlet.FilterChain;

class IdempotencyKeyFilterTest {

    private final IdempotencyKeyFilter filter = new IdempotencyKeyFilter();

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void replaysCached2xxResponseForSameUserAndKey() throws Exception {
        setAuth(10L);
        AtomicInteger calls = new AtomicInteger();
        FilterChain chain = (req, res) -> {
            calls.incrementAndGet();
            var httpRes = (jakarta.servlet.http.HttpServletResponse) res;
            httpRes.setStatus(201);
            httpRes.setContentType("application/json");
            httpRes.getOutputStream().write("{\"id\":\"ot-1\"}".getBytes(StandardCharsets.UTF_8));
        };

        var req1 = new MockHttpServletRequest("POST", "/api/v1/ot");
        req1.addHeader(IdempotencyKeyFilter.HEADER, "key-abc-123");
        var res1 = new MockHttpServletResponse();
        filter.doFilter(req1, res1, chain);

        var req2 = new MockHttpServletRequest("POST", "/api/v1/ot");
        req2.addHeader(IdempotencyKeyFilter.HEADER, "key-abc-123");
        var res2 = new MockHttpServletResponse();
        filter.doFilter(req2, res2, chain);

        assertThat(calls.get()).isEqualTo(1);
        assertThat(res1.getStatus()).isEqualTo(201);
        assertThat(res2.getStatus()).isEqualTo(201);
        assertThat(res2.getHeader(IdempotencyKeyFilter.REPLAY_HEADER)).isEqualTo("true");
        assertThat(res2.getContentAsString()).isEqualTo("{\"id\":\"ot-1\"}");
    }

    @Test
    void isolatesCachedResponsePerUser() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        FilterChain chain = (req, res) -> {
            int n = calls.incrementAndGet();
            var httpRes = (jakarta.servlet.http.HttpServletResponse) res;
            httpRes.setStatus(201);
            httpRes.getOutputStream().write(("{\"n\":" + n + "}").getBytes(StandardCharsets.UTF_8));
        };

        setAuth(10L);
        var req1 = new MockHttpServletRequest("POST", "/api/v1/ot/123/insumos");
        req1.addHeader(IdempotencyKeyFilter.HEADER, "shared-key");
        filter.doFilter(req1, new MockHttpServletResponse(), chain);

        setAuth(20L);
        var req2 = new MockHttpServletRequest("POST", "/api/v1/ot/123/insumos");
        req2.addHeader(IdempotencyKeyFilter.HEADER, "shared-key");
        var res2 = new MockHttpServletResponse();
        filter.doFilter(req2, res2, chain);

        assertThat(calls.get()).isEqualTo(2);
        assertThat(res2.getHeader(IdempotencyKeyFilter.REPLAY_HEADER)).isNull();
        assertThat(res2.getContentAsString()).isEqualTo("{\"n\":2}");
    }

    @Test
    void doesNotCacheErrorResponses() throws Exception {
        setAuth(10L);
        AtomicInteger calls = new AtomicInteger();
        FilterChain chain = (req, res) -> {
            int n = calls.incrementAndGet();
            var httpRes = (jakarta.servlet.http.HttpServletResponse) res;
            httpRes.setStatus(n == 1 ? 500 : 201);
        };

        var req1 = new MockHttpServletRequest("POST", "/api/v1/ot");
        req1.addHeader(IdempotencyKeyFilter.HEADER, "retry-after-500");
        var res1 = new MockHttpServletResponse();
        filter.doFilter(req1, res1, chain);

        var req2 = new MockHttpServletRequest("POST", "/api/v1/ot");
        req2.addHeader(IdempotencyKeyFilter.HEADER, "retry-after-500");
        var res2 = new MockHttpServletResponse();
        filter.doFilter(req2, res2, chain);

        assertThat(calls.get()).isEqualTo(2);
        assertThat(res1.getStatus()).isEqualTo(500);
        assertThat(res2.getStatus()).isEqualTo(201);
    }

    private static void setAuth(long id) {
        var principal = new AuthenticatedUser(new UsuarioId(id), Rol.CLIENTE);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.authorities()));
    }
}
