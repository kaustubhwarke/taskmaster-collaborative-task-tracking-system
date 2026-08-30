package com.taskmaster.security.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RateLimitingFilterTest {

    @Test
    void unrelatedPath_passesThroughWithoutLimiting() throws Exception {
        RateLimitProperties properties = new RateLimitProperties();
        RateLimitingFilter filter = new RateLimitingFilter(properties);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/tasks/me");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = org.mockito.Mockito.mock(FilterChain.class);

        filter.doFilterInternal(request, response, chain);

        verify(chain, times(1)).doFilter(request, response);
    }

    @Test
    void loginPath_allowsRequestsWithinCapacity() throws Exception {
        RateLimitProperties properties = new RateLimitProperties();
        properties.setLogin(new RateLimitProperties.Rule(2, 2));
        RateLimitingFilter filter = new RateLimitingFilter(properties);
        FilterChain chain = org.mockito.Mockito.mock(FilterChain.class);

        for (int i = 0; i < 2; i++) {
            MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
            request.setRemoteAddr("10.0.0.1");
            MockHttpServletResponse response = new MockHttpServletResponse();
            filter.doFilterInternal(request, response, chain);
            assertThat(response.getStatus()).isEqualTo(200);
        }
        verify(chain, times(2)).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void loginPath_rejectsRequestsBeyondCapacityWith429() throws Exception {
        RateLimitProperties properties = new RateLimitProperties();
        properties.setLogin(new RateLimitProperties.Rule(1, 1));
        RateLimitingFilter filter = new RateLimitingFilter(properties);
        FilterChain chain = org.mockito.Mockito.mock(FilterChain.class);

        MockHttpServletRequest first = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        first.setRemoteAddr("10.0.0.2");
        filter.doFilterInternal(first, new MockHttpServletResponse(), chain);

        MockHttpServletRequest second = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        second.setRemoteAddr("10.0.0.2");
        MockHttpServletResponse secondResponse = new MockHttpServletResponse();
        filter.doFilterInternal(second, secondResponse, chain);

        assertThat(secondResponse.getStatus()).isEqualTo(429);
        assertThat(secondResponse.getHeader("Retry-After")).isEqualTo("60");
        verify(chain, times(1)).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void differentClientIps_areRateLimitedIndependently() throws Exception {
        RateLimitProperties properties = new RateLimitProperties();
        properties.setLogin(new RateLimitProperties.Rule(1, 1));
        RateLimitingFilter filter = new RateLimitingFilter(properties);
        FilterChain chain = org.mockito.Mockito.mock(FilterChain.class);

        MockHttpServletRequest fromIpA = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        fromIpA.setRemoteAddr("10.0.0.10");
        MockHttpServletResponse responseA = new MockHttpServletResponse();
        filter.doFilterInternal(fromIpA, responseA, chain);

        MockHttpServletRequest fromIpB = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        fromIpB.setRemoteAddr("10.0.0.11");
        MockHttpServletResponse responseB = new MockHttpServletResponse();
        filter.doFilterInternal(fromIpB, responseB, chain);

        assertThat(responseA.getStatus()).isEqualTo(200);
        assertThat(responseB.getStatus()).isEqualTo(200);
    }

    @Test
    void usesXForwardedForHeaderWhenPresent() throws Exception {
        RateLimitProperties properties = new RateLimitProperties();
        properties.setRegister(new RateLimitProperties.Rule(1, 1));
        RateLimitingFilter filter = new RateLimitingFilter(properties);
        FilterChain chain = org.mockito.Mockito.mock(FilterChain.class);

        MockHttpServletRequest first = new MockHttpServletRequest("POST", "/api/v1/auth/register");
        first.addHeader("X-Forwarded-For", "203.0.113.5, 10.0.0.1");
        filter.doFilterInternal(first, new MockHttpServletResponse(), chain);

        MockHttpServletRequest second = new MockHttpServletRequest("POST", "/api/v1/auth/register");
        second.addHeader("X-Forwarded-For", "203.0.113.5, 10.0.0.2");
        MockHttpServletResponse secondResponse = new MockHttpServletResponse();
        filter.doFilterInternal(second, secondResponse, chain);

        assertThat(secondResponse.getStatus()).isEqualTo(429);
    }
}
