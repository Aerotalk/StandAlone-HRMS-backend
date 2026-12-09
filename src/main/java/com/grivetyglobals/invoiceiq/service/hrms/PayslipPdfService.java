package com.grivetyglobals.invoiceiq.service.hrms;

import com.grivetyglobals.invoiceiq.entity.User;
import com.grivetyglobals.invoiceiq.entity.hrms.PayrollRunDetail;
import com.grivetyglobals.invoiceiq.entity.hrms.PayrollRunDetailComponent;
import com.grivetyglobals.invoiceiq.entity.hrms.PayslipTemplate;
import com.grivetyglobals.invoiceiq.exception.ResourceNotFoundException;
import com.grivetyglobals.invoiceiq.repository.hrms.PayrollRunDetailComponentRepository;
import com.grivetyglobals.invoiceiq.repository.hrms.PayrollRunDetailRepository;
import com.grivetyglobals.invoiceiq.repository.hrms.PayslipTemplateRepository;
import com.grivetyglobals.invoiceiq.security.SecurityUtils;
import com.grivetyglobals.invoiceiq.security.TenantAccessGuard;
import com.grivetyglobals.invoiceiq.service.AuditService;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import lombok.RequiredArgsConstructor;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.safety.Safelist;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * AUD-014, AUD-003, AUD-011 (ISO A.8.28 / SOC 2 CC6.6):
 * Hardened server-side payslip PDF generator:
 *  - Enforces TenantAccessGuard + employee ownership / payroll.view check
 *  - HTML-escapes all interpolated fields (prevents HTML/PDF injection)
 *  - Sanitizes custom layoutHTML templates via Jsoup Safelist
 *  - Blocks all external/internal HTTP/HTTPS/file URI fetches in PdfRendererBuilder (prevents SSRF)
 *  - Audits PDF_DOWNLOADED events
 */
@Service
@RequiredArgsConstructor
public class PayslipPdfService {

    private final PayrollRunDetailRepository detailRepository;
    private final PayrollRunDetailComponentRepository componentRepository;
    private final PayslipTemplateRepository templateRepository;
    private final TenantAccessGuard tenantAccessGuard;
    private final AuditService auditService;

    private static final Safelist TEMPLATE_SAFELIST = Safelist.relaxed()
            .addTags("html", "head", "body", "style", "table", "thead", "tbody", "tfoot", "tr", "th", "td", "div", "span", "p", "h1", "h2", "h3", "h4", "hr", "br")
            .addAttributes(":all", "class", "style", "colspan", "rowspan", "align")
            .removeTags("script", "iframe", "object", "embed", "link", "meta", "img", "svg", "form", "input");

    public byte[] generatePayslipPdf(UUID detailId) {
        PayrollRunDetail detail = detailRepository.findById(detailId)
                .orElseThrow(() -> new ResourceNotFoundException("Payroll run detail not found."));

        // AUD-003: Verify tenant and ownership
        UUID orgId = detail.getPayrollRun().getOrganization().getId();
        tenantAccessGuard.assertOrganizationAccess(orgId, "PayrollRunDetail", detailId);

        User currentUser = SecurityUtils.getCurrentUser();
        boolean isPayrollAdmin = currentUser.getAuthorities().stream().anyMatch(a ->
                a.getAuthority().equals("hrms.payroll.manage")
                        || a.getAuthority().equals("hrms.payroll.view")
                        || a.getAuthority().equals("ROLE_SUPER_ADMIN")
                        || a.getAuthority().equals("ROLE_ORG_ADMIN")
                        || a.getAuthority().equals("ROLE_COMPANY_ADMIN"));
        boolean isOwnPayslip = detail.getEmployee() != null
                && detail.getEmployee().getUser() != null
                && detail.getEmployee().getUser().getId().equals(currentUser.getId());

        if (!isPayrollAdmin && !isOwnPayslip) {
            throw new AccessDeniedException("You are not authorized to access this payslip.");
        }

        List<PayrollRunDetailComponent> components = componentRepository.findByPayrollRunDetailId(detailId);

        List<PayslipTemplate> templates = templateRepository.findByOrganizationId(orgId);
        PayslipTemplate template = templates.stream()
                .filter(t -> Boolean.TRUE.equals(t.getSetAsDefault()))
                .findFirst()
                .orElse(templates.isEmpty() ? null : templates.get(0));

        String rawLayout = (template != null && template.getLayoutHTML() != null && !template.getLayoutHTML().isBlank())
                ? sanitizeCustomTemplate(template.getLayoutHTML())
                : getDefaultHtml();

        // AUD-014: Escape every interpolated string to prevent HTML/PDF injection
        String employeeName = escapeHtml(
                (detail.getEmployee().getFirstName() != null ? detail.getEmployee().getFirstName() : "")
                        + " " + (detail.getEmployee().getLastName() != null ? detail.getEmployee().getLastName() : ""));
        String employeeCode = escapeHtml(detail.getEmployee().getEmployeeCode());
        String payrollPeriod = escapeHtml(detail.getPayrollRun().getPayrollPeriod());
        String grossPay = escapeHtml(detail.getGross() != null ? detail.getGross().toPlainString() : "0.00");
        String netPay = escapeHtml(detail.getNet() != null ? detail.getNet().toPlainString() : "0.00");
        String totalDeductions = escapeHtml(detail.getTotalDeductions() != null ? detail.getTotalDeductions().toPlainString() : "0.00");

        StringBuilder earningsHtml = new StringBuilder();
        StringBuilder deductionsHtml = new StringBuilder();
        for (PayrollRunDetailComponent comp : components) {
            String row = "<tr><td>" + escapeHtml(comp.getComponentName()) + "</td><td style='text-align:right'>"
                    + escapeHtml(comp.getAmount() != null ? comp.getAmount().toPlainString() : "0.00") + "</td></tr>";
            if ("EARNING".equalsIgnoreCase(comp.getType())) {
                earningsHtml.append(row);
            } else {
                deductionsHtml.append(row);
            }
        }

        String populated = rawLayout
                .replace("{{employeeName}}", employeeName)
                .replace("{{employeeCode}}", employeeCode)
                .replace("{{payrollPeriod}}", payrollPeriod)
                .replace("{{grossPay}}", grossPay)
                .replace("{{netPay}}", netPay)
                .replace("{{totalDeductions}}", totalDeductions)
                .replace("{{earningsTableRows}}", earningsHtml.toString())
                .replace("{{deductionsTableRows}}", deductionsHtml.toString());

        Document doc = Jsoup.parse(populated);
        doc.outputSettings().syntax(Document.OutputSettings.Syntax.xml);
        String finalHtml = doc.html();

        try (ByteArrayOutputStream os = new ByteArrayOutputStream()) {
            PdfRendererBuilder builder = new PdfRendererBuilder();
            builder.useFastMode();
            // AUD-014: Strict SSRF prevention — block ALL external/internal URI & HTTP stream fetches
            builder.useUriResolver((baseUri, uri) -> null);
            builder.useProtocolsStreamImplementation(url -> {
                throw new SecurityException("External URI fetching is disabled during PDF generation.");
            }, "http", "https", "file", "ftp");
            builder.withHtmlContent(finalHtml, null);
            builder.toStream(os);
            builder.run();

            auditService.logSecurityEvent("PDF_DOWNLOADED", "PayrollRunDetail", detailId,
                    Map.of("documentType", "PAYSLIP", "period", detail.getPayrollRun().getPayrollPeriod()),
                    currentUser.getId(), orgId);
            return os.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate payslip PDF.", e);
        }
    }

    public static String sanitizeCustomTemplate(String rawHtml) {
        if (rawHtml == null) return "";
        // Strip CSS url(...) and @import directives that could trigger external requests
        String noExternalCss = rawHtml
                .replaceAll("(?i)@import[^;]+;", "")
                .replaceAll("(?i)url\\s*\\([^)]*\\)", "");
        String cleanedBody = Jsoup.clean(noExternalCss, TEMPLATE_SAFELIST);
        return "<!DOCTYPE html><html><head><style>"
                + "body { font-family: sans-serif; } table { width: 100%; border-collapse: collapse; margin-top: 10px; } "
                + "th, td { border: 1px solid #ddd; padding: 8px; } th { background-color: #f2f2f2; text-align: left; }"
                + "</style></head><body>" + cleanedBody + "</body></html>";
    }

    private static String escapeHtml(String value) {
        return value == null ? "" : HtmlUtils.htmlEscape(value);
    }

    private String getDefaultHtml() {
        try {
            Path path = Paths.get("Document_Templates", "payslip.html");
            if (Files.exists(path)) {
                return sanitizeCustomTemplate(Files.readString(path, StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) {}

        return "<!DOCTYPE html><html><head><style>"
                + "body { font-family: sans-serif; } table { width: 100%; border-collapse: collapse; margin-top: 10px; } "
                + "th, td { border: 1px solid #ddd; padding: 8px; } th { background-color: #f2f2f2; text-align: left; } "
                + ".header { text-align: center; margin-bottom: 20px; } "
                + ".summary { margin-top: 20px; font-weight: bold; text-align: right; }"
                + "</style></head><body>"
                + "<div class='header'><h2>Payslip</h2><p>{{employeeName}} ({{employeeCode}}) - {{payrollPeriod}}</p></div>"
                + "<h3>Earnings</h3>"
                + "<table><thead><tr><th>Component</th><th style='text-align:right'>Amount</th></tr></thead><tbody>{{earningsTableRows}}</tbody></table>"
                + "<h3>Deductions</h3>"
                + "<table><thead><tr><th>Component</th><th style='text-align:right'>Amount</th></tr></thead><tbody>{{deductionsTableRows}}</tbody></table>"
                + "<div class='summary'>"
                + "<p>Gross Pay: {{grossPay}}</p>"
                + "<p>Total Deductions: {{totalDeductions}}</p>"
                + "<h3>Net Pay: {{netPay}}</h3>"
                + "</div>"
                + "</body></html>";
    }
}
