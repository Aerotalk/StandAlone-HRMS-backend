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
                    <title>EdgeStone HRMS — Backend API</title>
                    <link rel="stylesheet" href="/welcome.css">
                </head>
                <body>
                    <div class="brand-bar">
                        <span class="brand-mark" aria-hidden="true">
                            <svg width="22" height="22" viewBox="0 0 32 32" fill="none">
                                <path d="M6 7h20v4.5H11.5v3.25H22v4.5H11.5v3.25H26V27H6V7z" fill="#FFFFFF"/>
                            </svg>
                        </span>
                        <span class="brand-name">Edge<span>Stone</span></span>
                        <span class="brand-tag">HRMS API</span>
                    </div>

                    <main class="card">
                        <header class="header">
                            <div class="badge">
                                <span class="dot" aria-hidden="true"></span>
                                All Systems Operational
                            </div>
                            <h1>EdgeStone HRMS Backend</h1>
                            <p class="subtitle">
                                Enterprise Workforce &amp; Operations API service is live and accepting authenticated requests.
                            </p>
                        </header>

                        <section class="panel" aria-label="Service status">
                            <div class="row">
                                <span class="label">Service</span>
                                <span class="value">EdgeStone HRMS (%s)</span>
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
                            EdgeStone Enterprise Platform &middot; JSON health at <a href="/actuator/health">/actuator/health</a>
                        </footer>
                    </main>
                </body>
                </html>
                """.formatted(safeModule, safeProfile);
    }
}
