package com.grivetyglobals.invoiceiq.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.grivetyglobals.invoiceiq.entity.Company;
import com.grivetyglobals.invoiceiq.entity.Organization;
import com.grivetyglobals.invoiceiq.entity.User;
import com.grivetyglobals.invoiceiq.repository.CompanyRepository;
import com.grivetyglobals.invoiceiq.repository.OrganizationRepository;
import com.grivetyglobals.invoiceiq.repository.UserRepository;
import com.grivetyglobals.invoiceiq.service.AuditLogWriter;
import com.grivetyglobals.invoiceiq.service.hrms.PayslipPdfService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * ISO 27001 & SOC 2 Automated Security Verification Suite
 * Covers: Security Headers (AUD-012), CSRF on JSON & multipart (AUD-005), RBAC Denial (AUD-002),
 * Cross-Tenant IDOR/BOLA (AUD-003), Lockout & JWT 15m TTL & Refresh Rotation/Reuse (AUD-008/009),
 * AES-GCM Encryption at Rest (AUD-007), File Upload Validation (AUD-004), PDF SSRF/XSS Sanitization (AUD-014),
 * TOTP MFA (AUD-009), and Audit Log PII Masking (AUD-011).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityComplianceIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private TotpService totpService;
    @Autowired private UserRepository userRepository;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private CompanyRepository companyRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @Test
    void securityHeadersArePresentOnResponses() throws Exception {
        mockMvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Request-ID"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().exists("Content-Security-Policy"))
                .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
                .andExpect(header().exists("Permissions-Policy"));
    }

    @Test
    void jwtExpiryIs15MinutesAndBootstrapIsDisabled() throws Exception {
        User admin = userRepository.findByEmail("admin@demo-hrms.local").orElseThrow();
        String jwt = jwtUtil.generateToken(admin);
        Date exp = jwtUtil.extractExpiration(jwt);
        long ttlMs = exp.getTime() - System.currentTimeMillis();
        assertThat(ttlMs).isGreaterThan(0).isLessThanOrEqualTo(900_000L + 5_000L);

        // AUD-013: /api/auth/setup-super-admin disabled by default
        mockMvc.perform(post("/api/auth/setup-super-admin")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"evil\",\"email\":\"evil@test.local\",\"password\":\"StrongPass@2026!\"}"))
                .andExpect(status().isForbidden());

        // AUD-013: /api/auth/me requires authentication
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void csrfBlocksCookieMutationsIncludingMultipartWithoutHeaderOrToken() throws Exception {
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@demo-hrms.local\",\"password\":\"HrmsAdmin@2026!\"}"))
                .andExpect(status().isOk())
                .andReturn();

        Cookie accessCookie = loginResult.getResponse().getCookie("access_token");
        Cookie xsrfCookie = loginResult.getResponse().getCookie("XSRF-TOKEN");
        assertThat(accessCookie).isNotNull();
        assertThat(xsrfCookie).isNotNull();
        assertThat(accessCookie.getMaxAge()).isLessThanOrEqualTo(900);

        // Multipart upload WITHOUT CSRF header/token MUST be blocked (AUD-005)
        MockMultipartFile safeTxt = new MockMultipartFile("file", "notes.txt", "text/plain", "hello".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/admin/files/upload")
                        .file(safeTxt)
                        .param("module", "general")
                        .cookie(accessCookie))
                .andExpect(status().isForbidden());

        // Multipart upload WITH X-Requested-With: XMLHttpRequest AND malicious HTML file -> blocked by AUD-004 (422)
        MockMultipartFile maliciousHtml = new MockMultipartFile("file", "xss.html", "text/html", "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/admin/files/upload")
                        .file(maliciousHtml)
                        .param("module", "general")
                        .header("X-Requested-With", "XMLHttpRequest")
                        .cookie(accessCookie))
                .andExpect(status().isUnprocessableEntity());

        // Path traversal module name -> blocked by AUD-004 (422)
        mockMvc.perform(multipart("/api/admin/files/upload")
                        .file(safeTxt)
                        .param("module", "../../etc")
                        .header("X-Requested-With", "XMLHttpRequest")
                        .cookie(accessCookie))
                .andExpect(status().isUnprocessableEntity());

        // Valid upload with double-submit X-XSRF-TOKEN succeeds
        mockMvc.perform(multipart("/api/admin/files/upload")
                        .file(safeTxt)
                        .param("module", "avatars")
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue())
                        .cookie(accessCookie, xsrfCookie))
                .andExpect(status().isOk());
    }

    @Test
    void rbacDeniesEmployeeFromAdminPayrollPerformanceAndAuditEndpoints() throws Exception {
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"employee@demo-hrms.local\",\"password\":\"HrmsUser@2026!\"}"))
                .andExpect(status().isOk())
                .andReturn();

        Cookie empCookie = loginResult.getResponse().getCookie("access_token");
        assertThat(empCookie).isNotNull();

        // Employee lacks hrms.payroll.view -> 403
        mockMvc.perform(get("/api/hrms/payroll/pay-components").cookie(empCookie))
                .andExpect(status().isForbidden());

        // Employee lacks hrms.performance.manage -> 403
        mockMvc.perform(post("/api/hrms/performance/rating-scales")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Requested-With", "XMLHttpRequest")
                        .cookie(empCookie)
                        .content("{\"scaleName\":\"Unauthorized\"}"))
                .andExpect(status().isForbidden());

        // Employee lacks audit.view -> 403
        mockMvc.perform(get("/api/admin/audit-logs").cookie(empCookie))
                .andExpect(status().isForbidden());
    }

    @Test
    void crossTenantAccessIsBlockedWith403() throws Exception {
        // Create Tenant B Organization & Company
        Organization orgB = organizationRepository.save(Organization.builder()
                .organizationCode("TENANT-B-ORG")
                .organizationName("Tenant B Corp")
                .organizationEmail("orgb@tenantb.local")
                .organizationPassword(passwordEncoder.encode("TenantB@2026!"))
                .legalName("Tenant B Corp Ltd")
                .status("ACTIVE")
                .build());
        Company companyB = companyRepository.save(Company.builder()
                .organization(orgB)
                .companyCode("TENANT-B-01")
                .companyName("Tenant B Subsidiary")
                .legalName("Tenant B Subsidiary Ltd")
                .email("companyb@tenantb.local")
                .status("ACTIVE")
                .build());

        // Log in as Tenant A admin
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@demo-hrms.local\",\"password\":\"HrmsAdmin@2026!\"}"))
                .andExpect(status().isOk())
                .andReturn();
        Cookie tenantACookie = loginResult.getResponse().getCookie("access_token");

        // Attempting to read Tenant B company or organization MUST fail with 403 (AUD-003)
        mockMvc.perform(get("/api/admin/companies/" + companyB.getId()).cookie(tenantACookie))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/organizations/" + orgB.getId()).cookie(tenantACookie))
                .andExpect(status().isForbidden());
    }

    @Test
    void refreshTokenRotationAndReuseDetectionRevokesSessions() throws Exception {
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@demo-hrms.local\",\"password\":\"HrmsAdmin@2026!\"}"))
                .andExpect(status().isOk())
                .andReturn();

        Cookie refresh1 = loginResult.getResponse().getCookie("refresh_token");
        assertThat(refresh1).isNotNull();

        // First refresh rotates token
        MvcResult refreshResult = mockMvc.perform(post("/api/auth/refresh")
                        .header("X-Requested-With", "XMLHttpRequest")
                        .cookie(refresh1))
                .andExpect(status().isOk())
                .andReturn();
        Cookie refresh2 = refreshResult.getResponse().getCookie("refresh_token");
        assertThat(refresh2).isNotNull();
        assertThat(refresh2.getValue()).isNotEqualTo(refresh1.getValue());

        // Replaying already-rotated refresh1 triggers reuse detection -> 401 and revokes refresh2!
        mockMvc.perform(post("/api/auth/refresh")
                        .header("X-Requested-With", "XMLHttpRequest")
                        .cookie(refresh1))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/refresh")
                        .header("X-Requested-With", "XMLHttpRequest")
                        .cookie(refresh2))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void accountLocksAfterFiveFailedLoginAttempts() throws Exception {
        Organization org = organizationRepository.findByOrganizationCode("DEMO-HRMS-ORG").orElseThrow();
        User lockTestUser = userRepository.save(User.builder()
                .username("Lockout Test")
                .email("lockout@demo-hrms.local")
                .password(passwordEncoder.encode("ValidStrongPass@2026!"))
                .emailVerified(true)
                .status("ACTIVE")
                .organization(org)
                .build());

        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"lockout@demo-hrms.local\",\"password\":\"WrongPassword123!\"}"))
                    .andExpect(status().isUnauthorized());
        }

        // 6th attempt even with CORRECT password MUST return 423 Locked (AUD-009)
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"lockout@demo-hrms.local\",\"password\":\"ValidStrongPass@2026!\"}"))
                .andExpect(status().isLocked());

        assertThat(userRepository.findById(lockTestUser.getId()).orElseThrow().isAccountLocked()).isTrue();
    }

    @Test
    void unitSecurityControlsEncryptionTotpPdfAndAuditMasking() {
        // AUD-007: AES-256-GCM encryption at rest produces randomized IV ciphertext
        AesGcmAttributeConverter converter = new AesGcmAttributeConverter();
        String c1 = converter.convertToDatabaseColumn("ABCDE1234F");
        String c2 = converter.convertToDatabaseColumn("ABCDE1234F");
        assertThat(c1).startsWith("v1:").isNotEqualTo("ABCDE1234F").isNotEqualTo(c2);
        assertThat(converter.convertToEntityAttribute(c1)).isEqualTo("ABCDE1234F");

        // AUD-009: TOTP MFA verification
        String secret = totpService.generateSecret();
        String validCode = totpService.generateCurrentCode(secret);
        assertThat(totpService.verifyCode(secret, validCode)).isTrue();
        assertThat(totpService.verifyCode(secret, "000000")).isFalse();

        // AUD-014: PDF template sanitization strips scripts, images, and CSS external URLs
        String sanitized = PayslipPdfService.sanitizeCustomTemplate(
                "<script>alert(1)</script><img src='http://169.254.169.254/latest/meta-data/'/><style>@import url('http://evil.com/x.css');</style><p>Safe</p>");
        assertThat(sanitized).doesNotContain("<script").doesNotContain("169.254.169.254").doesNotContain("@import").contains("Safe");

        // AUD-011: Audit log PII masking
        Map<String, Object> masked = AuditLogWriter.maskSensitiveMap(Map.of(
                "panNumber", "ABCDE1234F",
                "password", "SecretPass@2026!",
                "status", "ACTIVE"
        ));
        assertThat(masked.get("panNumber")).isEqualTo("[REDACTED]");
        assertThat(masked.get("password")).isEqualTo("[REDACTED]");
        assertThat(masked.get("status")).isEqualTo("ACTIVE");
    }
}
