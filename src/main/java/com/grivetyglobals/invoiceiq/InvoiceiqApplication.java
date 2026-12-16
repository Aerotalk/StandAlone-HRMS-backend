package com.grivetyglobals.invoiceiq;

import com.grivetyglobals.invoiceiq.config.StartupDiagnosticsLogger;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisRepositoriesAutoConfiguration;
import org.springframework.boot.context.event.ApplicationFailedEvent;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.ApplicationListener;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication(exclude = {
        RedisAutoConfiguration.class,
        RedisRepositoriesAutoConfiguration.class
})
@EnableScheduling
@EnableAsync
@EnableCaching
@EnableJpaRepositories(basePackages = "com.grivetyglobals.invoiceiq.repository")
public class InvoiceiqApplication {

    private static final Logger log = LogManager.getLogger(InvoiceiqApplication.class);

    public static void main(String[] args) {
        System.getenv().forEach((key, val) -> {
            if (val != null && val.startsWith("\"") && val.endsWith("\"") && val.length() > 1) {
                System.setProperty(key, val.substring(1, val.length() - 1));
            }
        });

        SpringApplication app = new SpringApplication(InvoiceiqApplication.class);
        app.addListeners((ApplicationListener<ApplicationFailedEvent>) event -> {
            Throwable ex = event.getException();
            Throwable root = ex;
            while (root != null && root.getCause() != null && root.getCause() != root) {
                root = root.getCause();
            }
            String dbUrl = StartupDiagnosticsLogger.sanitizeJdbcUrl(
                    System.getenv("DB_URL") != null ? System.getenv("DB_URL") : System.getProperty("DB_URL"));
            log.fatal("startup_failed rootCauseType={} rootCauseMessage={} envDbUrl={}",
                    root != null ? root.getClass().getName() : "unknown",
                    root != null && root.getMessage() != null ? root.getMessage() : "none",
                    dbUrl,
                    ex);
        });
        app.run(args);
    }
}
