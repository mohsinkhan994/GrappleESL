package com.grapple.esl.auth;

import java.time.Clock;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import static org.junit.jupiter.api.Assertions.*;

class SecurityBoundaryTest {
    @Test
    void perAddressAndGlobalLimitsResetAndBoundMemory() {
        var limiter = new AuthRateLimitFilter.Window(2, 3);
        assertTrue(limiter.allow("a", 1));
        assertTrue(limiter.allow("a", 1));
        assertFalse(limiter.allow("a", 1));
        assertTrue(limiter.allow("b", 1));
        assertFalse(limiter.allow("c", 1));
        assertTrue(limiter.allow("c", 2));
    }

    @Test
    void registrationFilterStopsRequestsBeforeReachingController() throws Exception {
        var filter =
                new AuthRateLimitFilter(
                        Clock.fixed(java.time.Instant.EPOCH, java.time.ZoneOffset.UTC));
        var calls = new AtomicInteger();
        for (int i = 0; i < 6; i++) {
            var request = new MockHttpServletRequest("POST", "/api/auth/register");
            request.setServletPath("/api/auth/register");
            request.setRemoteAddr("192.0.2.1");
            var response = new MockHttpServletResponse();
            filter.doFilter(request, response, (req, res) -> calls.incrementAndGet());
            assertEquals(i < 5 ? 200 : 429, response.getStatus());
            if (i == 5) assertEquals("60", response.getHeader("Retry-After"));
        }
        assertEquals(5, calls.get());
    }

    @Test
    void configuredHttpsOriginWorksThroughInternalHttpAndRejectsOtherOrigins() throws Exception {
        var filter = new SecurityConfig.OriginFilter("https://demo.example.test/");
        var calls = new AtomicInteger();
        for (String origin :
                new String[] {
                    "https://demo.example.test:443",
                    "https://other.example.test",
                    "http://demo.example.test"
                }) {
            var request = new MockHttpServletRequest("POST", "/api/auth/login");
            request.addHeader("Host", "internal:8080");
            request.addHeader("Origin", origin);
            var response = new MockHttpServletResponse();
            filter.doFilter(request, response, (req, res) -> calls.incrementAndGet());
            assertEquals(origin.contains(":443") ? 200 : 403, response.getStatus());
        }
        assertEquals(1, calls.get());
    }

    @Test
    void staleBrowserIdentityCannotReachMutationHandler() throws Exception {
        var jwt =
                Jwt.withTokenValue("test")
                        .header("alg", "HS256")
                        .subject("user")
                        .claim("jti", "current-session")
                        .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
        try {
            var filter = new SecurityConfig.SessionIdentityFilter();
            var calls = new AtomicInteger();
            for (String expected : new String[] {"stale-session", "current-session"}) {
                var request = new MockHttpServletRequest("POST", "/api/stores/test/products");
                request.addHeader(SecurityConfig.SESSION_HEADER, expected);
                var response = new MockHttpServletResponse();
                filter.doFilter(request, response, (req, res) -> calls.incrementAndGet());
                assertEquals(expected.equals("current-session") ? 200 : 401, response.getStatus());
                assertEquals("current-session", response.getHeader(SecurityConfig.SESSION_HEADER));
                assertEquals("no-store", response.getHeader("Cache-Control"));
            }
            assertEquals(1, calls.get());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
