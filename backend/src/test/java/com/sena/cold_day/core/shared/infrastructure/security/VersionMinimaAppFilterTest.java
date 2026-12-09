package com.sena.cold_day.core.shared.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import tools.jackson.databind.json.JsonMapper;

class VersionMinimaAppFilterTest {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private MockHttpServletResponse ejecutar(int min, String build) throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/ot");
        if (build != null) {
            req.addHeader("X-App-Build", build);
        }
        MockHttpServletResponse res = new MockHttpServletResponse();
        new VersionMinimaAppFilter(min, MAPPER).doFilter(req, res, new MockFilterChain());
        return res;
    }

    @Test
    void compilacionMenorQueLaMinimaRecibe426() throws Exception {
        assertThat(ejecutar(5, "4").getStatus()).isEqualTo(426);
    }

    @Test
    void compilacionIgualOMayorPasa() throws Exception {
        assertThat(ejecutar(5, "5").getStatus()).isEqualTo(200);
        assertThat(ejecutar(5, "9").getStatus()).isEqualTo(200);
    }

    @Test
    void sinHeaderOConControlApagadoPasa() throws Exception {
        assertThat(ejecutar(5, null).getStatus()).isEqualTo(200);
        assertThat(ejecutar(0, "1").getStatus()).isEqualTo(200);
        assertThat(ejecutar(5, "abc").getStatus()).isEqualTo(200);
    }
}
