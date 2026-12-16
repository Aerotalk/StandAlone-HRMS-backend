package com.grivetyglobals.invoiceiq.aspect;

import com.grivetyglobals.invoiceiq.config.RequestLoggingFilter;
import com.grivetyglobals.invoiceiq.entity.User;
import jakarta.servlet.http.HttpServletRequest;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.slf4j.MDC;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * AUD-001 & AUD-018 (ISO A.8.11, A.8.15 / SOC 2 CC6.1, C1.1):
 * Strictly non-PII structured API & service telemetry aspect backed by Log4j2.
 * NEVER logs request payloads, method arguments, response bodies, passwords, tokens, cookies, or PII fields.
 */
@Aspect
@Component
public class LoggingAspect {

    private static final Logger log = LogManager.getLogger(LoggingAspect.class);
    private static final long SLOW_CONTROLLER_MS = 2_000L;
    private static final long SLOW_SERVICE_MS = 1_500L;

    @Pointcut("within(@org.springframework.web.bind.annotation.RestController *)")
    public void controllerPointcut() {}

    @Pointcut("within(@org.springframework.stereotype.Service *) " +
            "&& !within(com.grivetyglobals.invoiceiq.service.AuditService) " +
            "&& !within(com.grivetyglobals.invoiceiq.service.AuditLogWriter)")
    public void servicePointcut() {}

    @Around("controllerPointcut()")
    public Object logControllerAround(ProceedingJoinPoint joinPoint) throws Throwable {
        String handler = joinPoint.getSignature().getDeclaringType().getSimpleName()
                + "." + joinPoint.getSignature().getName();
        String method = "UNKNOWN";
        String path = "UNKNOWN";

        ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs != null) {
            HttpServletRequest request = attrs.getRequest();
            method = request.getMethod();
            path = request.getRequestURI();
        }

        String actorId = resolveActorId();
        String tenantId = resolveTenantId();
        String correlationId = resolveCorrelationId();
        long startNanos = System.nanoTime();

        try {
            Object result = joinPoint.proceed();
            long durationMs = (System.nanoTime() - startNanos) / 1_000_000;
            int status = (result instanceof ResponseEntity<?> re) ? re.getStatusCode().value() : 200;

            if (durationMs >= SLOW_CONTROLLER_MS) {
                log.warn("slow_api_request method={} path={} handler={} actorId={} tenantId={} status={} durationMs={} correlationId={}",
                        method, path, handler, actorId, tenantId, status, durationMs, correlationId);
            } else if ("/".equals(path) || "/health".equals(path)) {
                log.debug("api_request method={} path={} handler={} status={} durationMs={} correlationId={}",
                        method, path, handler, status, durationMs, correlationId);
            } else {
                log.info("api_request method={} path={} handler={} actorId={} tenantId={} status={} durationMs={} correlationId={}",
                        method, path, handler, actorId, tenantId, status, durationMs, correlationId);
            }
            return result;
        } catch (Throwable ex) {
            long durationMs = (System.nanoTime() - startNanos) / 1_000_000;
            log.warn("api_error method={} path={} handler={} actorId={} tenantId={} exception={} durationMs={} correlationId={}",
                    method, path, handler, actorId, tenantId, ex.getClass().getSimpleName(), durationMs, correlationId);
            throw ex;
        }
    }

    @Around("servicePointcut()")
    public Object logServiceAround(ProceedingJoinPoint joinPoint) throws Throwable {
        String serviceMethod = joinPoint.getSignature().getDeclaringType().getSimpleName()
                + "." + joinPoint.getSignature().getName();
        long startNanos = System.nanoTime();

        try {
            Object result = joinPoint.proceed();
            long durationMs = (System.nanoTime() - startNanos) / 1_000_000;
            if (durationMs >= SLOW_SERVICE_MS) {
                log.warn("slow_service_call service={} durationMs={} actorId={} tenantId={} correlationId={}",
                        serviceMethod, durationMs, resolveActorId(), resolveTenantId(), resolveCorrelationId());
            } else {
                log.debug("service_call service={} durationMs={} correlationId={}",
                        serviceMethod, durationMs, resolveCorrelationId());
            }
            return result;
        } catch (Throwable ex) {
            long durationMs = (System.nanoTime() - startNanos) / 1_000_000;
            log.warn("service_error service={} exception={} durationMs={} actorId={} tenantId={} correlationId={}",
                    serviceMethod, ex.getClass().getSimpleName(), durationMs,
                    resolveActorId(), resolveTenantId(), resolveCorrelationId());
            throw ex;
        }
    }

    private String resolveActorId() {
        String mdcActor = MDC.get(RequestLoggingFilter.MDC_ACTOR_KEY);
        if (mdcActor != null && !mdcActor.isBlank()) {
            return mdcActor;
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof User user && user.getId() != null) {
            return user.getId().toString();
        }
        return "anonymous";
    }

    private String resolveTenantId() {
        String mdcTenant = MDC.get(RequestLoggingFilter.MDC_TENANT_KEY);
        return (mdcTenant != null && !mdcTenant.isBlank()) ? mdcTenant : "none";
    }

    private String resolveCorrelationId() {
        String cid = MDC.get(RequestLoggingFilter.MDC_KEY);
        return (cid != null && !cid.isBlank()) ? cid : "none";
    }
}
