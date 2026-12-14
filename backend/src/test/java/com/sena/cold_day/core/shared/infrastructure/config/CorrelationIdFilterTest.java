package com.sena.cold_day.core.shared.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class CorrelationIdFilterTest {

    private final CorrelationIdFilter filter = new CorrelationIdFilter();

    @Test
    void propagatesValidHeaderAndCleansMdc() throws Exception {
        var req = new MockHttpServletRequest("GET", "/api/v1/ot");
        req.addHeader(CorrelationIdFilter.HEADER, "req-123.abc_9");
        var res = new MockHttpServletResponse();

        filter.doFilter(req, res, new MockFilterChain());

        assertThat(res.getHeader(CorrelationIdFilter.HEADER)).isEqualTo("req-123.abc_9");
        assertThat(MDC.get(CorrelationIdFilter.MDC_KEY)).isNull();
    }

    @Test
    void replacesInvalidHeaderWithGeneratedUuid() throws Exception {
        var req = new MockHttpServletRequest("GET", "/api/v1/ot");
        req.addHeader(CorrelationIdFilter.HEADER, "bad\nheader value!");
        var res = new MockHttpServletResponse();

        filter.doFilter(req, res, new MockFilterChain());

        String header = res.getHeader(CorrelationIdFilter.HEADER);
        assertThat(header).isNotBlank().isNotEqualTo("bad\nheader value!");
        assertThat(MDC.get(CorrelationIdFilter.MDC_KEY)).isNull();
    }
}
