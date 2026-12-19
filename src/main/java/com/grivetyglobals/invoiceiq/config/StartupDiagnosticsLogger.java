package com.grivetyglobals.invoiceiq.config;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Arrays;

/**
 * Emits a structured, secret-free Log4j2 readiness summary once the backend finishes booting
 * so operators can immediately verify active profile, database target, security flags, and storage mode.
 */
@Lazy(false)
@Component
public class StartupDiagnosticsLogger {

    private static final Logger log = LogManager.getLogger(StartupDiagnosticsLogger.class);

    private final Environment environment;

    @Value("${server.port:8080}")
    private String serverPort;

    @Value("${app.module:HRMS}")
    private String appModule;

    @Value("${spring.datasource.url:}")
    private String datasourceUrl;

    @Value("${spring.jpa.hibernate.ddl-auto:update}")
    private String ddlAuto;

    @Value("${cors.allowed-origins:}")
    private String corsAllowedOrigins;

    @Value("${security.cookie-secure:true}")
    private boolean cookieSecure;

    @Value("${security.cookie-same-site:Lax}")
    private String cookieSameSite;

    @Value("${security.require-admin-mfa:false}")
    private boolean requireAdminMfa;

    @Value("${security.rate-limit.auth-per-minute:10}")
    private int authRateLimit;

    @Value("${security.rate-limit.api-per-minute:120}")
    private int apiRateLimit;

    @Value("${app.redis.enabled:false}")
    private boolean redisEnabled;

    @Value("${cloud.s3.enabled:false}")
    private boolean s3Enabled;

    @Value("${springdoc.swagger-ui.enabled:false}")
    private boolean swaggerEnabled;

    @Value("${app.seed-demo-data:true}")
    private boolean seedDemoData;

    @Value("${app.allow-bootstrap:false}")
    private boolean allowBootstrap;

    public StartupDiagnosticsLogger(Environment environment) {
        this.environment = environment;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        String profiles = String.join(",", environment.getActiveProfiles());
        if (profiles.isBlank()) {
            profiles = String.join(",", environment.getDefaultProfiles());
        }
        String sanitizedDbUrl = sanitizeJdbcUrl(datasourceUrl);
        long corsCount = Arrays.stream(corsAllowedOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .count();

        log.info(
                "startup_ready module={} profiles={} port={} dbUrl={} ddlAuto={} redisEnabled={} s3Enabled={} swaggerEnabled={} seedDemoData={} allowBootstrap={} cookieSecure={} cookieSameSite={} requireAdminMfa={} authRateLimitPerMin={} apiRateLimitPerMin={} corsOriginCount={}",
                appModule, profiles, serverPort, sanitizedDbUrl, ddlAuto,
                redisEnabled, s3Enabled, swaggerEnabled, seedDemoData, allowBootstrap,
                cookieSecure, cookieSameSite, requireAdminMfa, authRateLimit, apiRateLimit, corsCount
        );
    }

    public static String sanitizeJdbcUrl(String url) {
        if (url == null || url.isBlank()) {
            return "<unset>";
        }
        // Strip any embedded user:password@ credentials and query parameters that may contain secrets
        String withoutQuery = url.contains("?") ? url.substring(0, url.indexOf('?')) : url;
        int schemeIdx = withoutQuery.indexOf("://");
        if (schemeIdx >= 0) {
            String scheme = withoutQuery.substring(0, schemeIdx + 3);
            String rest = withoutQuery.substring(schemeIdx + 3);
            int atIdx = rest.lastIndexOf('@');
            if (atIdx >= 0) {
                return scheme + rest.substring(atIdx + 1);
            }
        }
        return withoutQuery;
    }
}
