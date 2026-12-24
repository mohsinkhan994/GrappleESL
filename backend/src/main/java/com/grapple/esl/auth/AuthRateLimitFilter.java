package com.grapple.esl.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Semaphore;
import org.springframework.web.filter.OncePerRequestFilter;

final class AuthRateLimitFilter extends OncePerRequestFilter {
    private final Clock clock;
    private final Window login = new Window(30, 120);
    private final Window passwordChange = new Window(10, 60);
    private final Window registration = new Window(5, 30);
    private final Semaphore concurrent = new Semaphore(4);

    AuthRateLimitFilter(Clock clock) {
        this.clock = clock;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Window limiter =
                switch (request.getServletPath()) {
                    case "/api/auth/login" -> login;
                    case "/api/auth/register" -> registration;
                    case "/api/auth/password" -> passwordChange;
                    default -> null;
                };
        if (limiter == null || !"POST".equals(request.getMethod())) {
            chain.doFilter(request, response);
            return;
        }
        if (!limiter.allow(request.getRemoteAddr(), clock.millis() / 60_000)
                || !concurrent.tryAcquire()) {
            response.setStatus(429);
            response.setHeader("Retry-After", "60");
            response.setContentType("application/json");
            response.getWriter()
                    .write("{\"error\":\"Too many authentication requests. Try again shortly.\"}");
            return;
        }
        try {
            chain.doFilter(request, response);
        } finally {
            concurrent.release();
        }
    }

    // shortcut: single-instance rate limits; use shared ingress limits if deploying multiple
    // backend replicas.
    static final class Window {
        private final int perAddress, totalLimit;
        private final Map<String, Integer> counts = new HashMap<>();
        private long minute = Long.MIN_VALUE;
        private int total;

        Window(int perAddress, int totalLimit) {
            this.perAddress = perAddress;
            this.totalLimit = totalLimit;
        }

        synchronized boolean allow(String address, long currentMinute) {
            if (minute != currentMinute) {
                counts.clear();
                total = 0;
                minute = currentMinute;
            }
            if (total >= totalLimit || counts.getOrDefault(address, 0) >= perAddress) return false;
            counts.merge(address, 1, Integer::sum);
            total++;
            return true;
        }
    }
}
