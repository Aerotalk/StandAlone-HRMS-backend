package com.grivetyglobals.invoiceiq.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;
import java.util.UUID;

/**
 * AUD-018: Correlation ID (X-Request-ID) and request context propagation into MDC/ThreadContext
 * and response headers, with sanitized HTTP access logging (no query params, headers, or payloads).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestLoggingFilter extends OncePerRequestFilter {

    public static final String CORRELATION_HEADER = "X-Request-ID";
    public static final String MDC_KEY = "correlationId";
    public static final String MDC_ACTOR_KEY = "actorId";
    public static final String MDC_TENANT_KEY = "tenantId";
    public static final String MDC_CLIENT_IP_KEY = "clientIp";
    public static final String MDC_METHOD_KEY = "httpMethod";
    public static final String MDC_PATH_KEY = "httpPath";

    private static final long SLOW_REQUEST_THRESHOLD_MS = 2_000L;
    private static final Set<String> QUIET_PATHS = Set.of("/", "/health", "/actuator/health", "/welcome.css", "/favicon.ico");
    private static final Logger log = LogManager.getLogger(RequestLoggingFilter.class);

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        String incomingId = request.getHeader(CORRELATION_HEADER);
        String correlationId = (incomingId != null && incomingId.matches("^[a-zA-Z0-9._-]{8,64}$"))
                ? incomingId
                : UUID.randomUUID().toString();

        String clientIp = extractClientIp(request);
        String method = request.getMethod();
        String uri = request.getRequestURI();

        MDC.put(MDC_KEY, correlationId);
        MDC.put(MDC_CLIENT_IP_KEY, clientIp);
        MDC.put(MDC_METHOD_KEY, method);
        MDC.put(MDC_PATH_KEY, uri);
        response.setHeader(CORRELATION_HEADER, correlationId);

        long startNanos = System.nanoTime();
        try {
            filterChain.doFilter(request, response);
        } finally {
            long durationMs = (System.nanoTime() - startNanos) / 1_000_000;
            int status = response.getStatus();
            String actorId = MDC.get(MDC_ACTOR_KEY) != null ? MDC.get(MDC_ACTOR_KEY) : "anonymous";
            String tenantId = MDC.get(MDC_TENANT_KEY) != null ? MDC.get(MDC_TENANT_KEY) : "none";

            if (status >= 500) {
                log.error("http_access method={} uri={} status={} durationMs={} clientIp={} actorId={} tenantId={} correlationId={}",
                        method, uri, status, durationMs, clientIp, actorId, tenantId, correlationId);
            } else if (status >= 400) {
                log.warn("http_access method={} uri={} status={} durationMs={} clientIp={} actorId={} tenantId={} correlationId={}",
                        method, uri, status, durationMs, clientIp, actorId, tenantId, correlationId);
            } else if (durationMs >= SLOW_REQUEST_THRESHOLD_MS) {
                log.warn("slow_http_request method={} uri={} status={} durationMs={} clientIp={} actorId={} tenantId={} correlationId={}",
                        method, uri, status, durationMs, clientIp, actorId, tenantId, correlationId);
            } else if (QUIET_PATHS.contains(uri)) {
                log.debug("http_access method={} uri={} status={} durationMs={} clientIp={} correlationId={}",
                        method, uri, status, durationMs, clientIp, correlationId);
            } else {
                log.info("http_access method={} uri={} status={} durationMs={} clientIp={} actorId={} tenantId={} correlationId={}",
                        method, uri, status, durationMs, clientIp, actorId, tenantId, correlationId);
            }

            MDC.remove(MDC_KEY);
            MDC.remove(MDC_ACTOR_KEY);
            MDC.remove(MDC_TENANT_KEY);
            MDC.remove(MDC_CLIENT_IP_KEY);
            MDC.remove(MDC_METHOD_KEY);
            MDC.remove(MDC_PATH_KEY);
        }
    }

    private String extractClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr() != null ? request.getRemoteAddr() : "unknown";
    }
}
