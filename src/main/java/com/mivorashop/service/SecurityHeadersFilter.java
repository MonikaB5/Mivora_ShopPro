package com.mivorashop.service;

import com.mivorashop.AppUser;
import com.mivorashop.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Adds OWASP-recommended security headers, optional Bearer JWT session resolution,
 * and sliding-window rate limiting on sensitive auth/payment endpoints.
 */
@Component
@Order(1)
public class SecurityHeadersFilter extends OncePerRequestFilter {

    private final SecurityTokenService tokenService;
    private final UserRepository users;
    private final boolean rateLimitEnabled;
    private final int maxAuthRequestsPerMinute;

    private final Map<String, WindowCounter> counters = new ConcurrentHashMap<>();

    public SecurityHeadersFilter(
            SecurityTokenService tokenService,
            UserRepository users,
            @Value("${app.rate-limit.enabled:true}") boolean rateLimitEnabled,
            @Value("${app.rate-limit.auth-per-minute:60}") int maxAuthRequestsPerMinute) {
        this.tokenService = tokenService;
        this.users = users;
        this.rateLimitEnabled = rateLimitEnabled;
        this.maxAuthRequestsPerMinute = maxAuthRequestsPerMinute;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        // Security headers
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("X-Frame-Options", "SAMEORIGIN");
        response.setHeader("Referrer-Policy", "strict-origin-when-cross-origin");
        response.setHeader("Permissions-Policy", "camera=(), microphone=(), geolocation=()");

        String path = request.getRequestURI();
        if (path.startsWith("/api/")) {
            response.setHeader("Cache-Control", "no-store");
        }

        // Rate limit sensitive auth / password reset / payment verification routes
        if (rateLimitEnabled && isSensitiveEndpoint(path, request.getMethod())) {
            String clientKey = clientIp(request) + ":" + path;
            if (!allowRequest(clientKey)) {
                response.setStatus(429);
                response.setContentType("application/json");
                response.getWriter().write("{\"message\":\"Too many requests. Please wait a minute and try again.\"}");
                return;
            }
        }

        // Optional Bearer JWT authentication alongside existing HttpSession cookie
        String authHeader = request.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            Long userId = tokenService.verifyJwtAndGetUserId(authHeader.substring(7).trim());
            if (userId != null) {
                AppUser user = users.findById(userId).orElse(null);
                if (user != null && ("ACTIVE".equals(user.status) || "APPROVED".equals(user.status))) {
                    HttpSession session = request.getSession(true);
                    if (session.getAttribute("userId") == null) {
                        session.setAttribute("userId", user.id);
                    }
                }
            }
        }

        filterChain.doFilter(request, response);
    }

    private boolean isSensitiveEndpoint(String path, String method) {
        if (!"POST".equalsIgnoreCase(method)) return false;
        if (path.startsWith("/api/payments/webhook/")) return false; // Server-to-server signed webhooks
        return path.equals("/api/auth/login")
                || path.equals("/api/auth/forgot-password")
                || path.equals("/api/auth/reset-password")
                || path.startsWith("/api/payments/");
    }

    private boolean allowRequest(String key) {
        long nowMinute = System.currentTimeMillis() / 60_000L;
        WindowCounter wc = counters.compute(key, (k, existing) -> {
            if (existing == null || existing.minute != nowMinute) {
                return new WindowCounter(nowMinute);
            }
            return existing;
        });
        return wc.count.incrementAndGet() <= maxAuthRequestsPerMinute;
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private static final class WindowCounter {
        final long minute;
        final AtomicInteger count = new AtomicInteger(0);
        WindowCounter(long minute) { this.minute = minute; }
    }
}
