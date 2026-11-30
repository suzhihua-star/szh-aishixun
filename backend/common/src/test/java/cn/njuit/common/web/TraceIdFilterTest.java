package cn.njuit.common.web;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import javax.servlet.FilterChain;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Implements: [T002] TraceId 透传与生成。
 */
class TraceIdFilterTest {

    private final TraceIdFilter filter = new TraceIdFilter();

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void generatesTraceIdWhenHeaderMissing() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/records");
        MockHttpServletResponse response = new MockHttpServletResponse();
        final String[] seen = new String[1];
        FilterChain chain = (req, res) -> seen[0] = TraceId.current();

        filter.doFilter(request, response, chain);

        String header = response.getHeader(TraceId.HEADER);
        assertThat(header).isNotBlank().hasSize(32);
        assertThat(seen[0]).isEqualTo(header);
        assertThat(MDC.get(TraceId.MDC_KEY)).isNull();
    }

    @Test
    void keepsUpstreamTraceId() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/records");
        request.addHeader(TraceId.HEADER, "upstream-trace-001");
        MockHttpServletResponse response = new MockHttpServletResponse();
        final String[] seen = new String[1];
        FilterChain chain = (req, res) -> seen[0] = TraceId.current();

        filter.doFilter(request, response, chain);

        assertThat(response.getHeader(TraceId.HEADER)).isEqualTo("upstream-trace-001");
        assertThat(seen[0]).isEqualTo("upstream-trace-001");
    }

    @Test
    void rejectsIllegalTraceId() {
        assertThat(TraceId.normalize("bad\nvalue")).hasSize(32);
        assertThat(TraceId.normalize("  ")).hasSize(32);
    }
}
