package com.grivetyglobals.invoiceiq.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.HtmlUtils;

/**
 * Serves the HTML welcome and system status page for the Standalone HRMS backend.
 */
@RestController
public class HealthController {

    @Value("${spring.profiles.active:prod}")
    private String activeProfile;

    @Value("${app.module:HRMS}")
    private String appModule;

    /**
     * Returns an HTML welcome & operational status page when the backend root or /health URL is hit.
     * Unsecured endpoint accessible by browsers, load balancers, and uptime monitors.
     *
     * @return HTML content representing the backend welcome page and health status
     */
    @GetMapping(value = {"/", "/health"}, produces = MediaType.TEXT_HTML_VALUE)
    public String healthCheck() {
        String safeProfile = HtmlUtils.htmlEscape(activeProfile);
        String safeModule = HtmlUtils.htmlEscape(appModule);

        return """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                    <meta charset="UTF-8">
                    <meta name="viewport" content="width=device-width, initial-scale=1.0">
                    <title>Standalone HRMS — Backend API</title>
                    <link rel="stylesheet" href="/welcome.css">
                </head>
                <body>
                    <main class="card">
                        <header class="header">
                            <div class="badge">
                                <span class="dot" aria-hidden="true"></span>
                                All Systems Operational
                            </div>
                            <h1>Standalone HRMS Backend</h1>
                            <p class="subtitle">
                                Welcome to the Standalone HRMS API service. Backend services are running and ready to accept authenticated requests.
                            </p>
                        </header>

                        <section class="panel" aria-label="Service status">
                            <div class="row">
                                <span class="label">Service</span>
                                <span class="value">Standalone HRMS (%s)</span>
                            </div>
                            <div class="row">
                                <span class="label">Status</span>
                                <span class="value value-ok">Healthy</span>
                            </div>
                            <div class="row">
                                <span class="label">Active Profile</span>
                                <span class="value">%s</span>
                            </div>
                            <div class="row">
                                <span class="label">API Base Path</span>
                                <span class="value value-accent">/api</span>
                            </div>
                            <div class="row">
                                <span class="label">Health Endpoint</span>
                                <span class="value value-accent">/actuator/health</span>
                            </div>
                        </section>

                        <footer class="footer">
                            Check JSON health at <a href="/actuator/health">/actuator/health</a>
                        </footer>
                    </main>
                </body>
                </html>
                """.formatted(safeModule, safeProfile);
    }
}
