package com.grivetyglobals.invoiceiq.service.hrms;

import com.grivetyglobals.invoiceiq.entity.Employee;
import com.grivetyglobals.invoiceiq.entity.Organization;
import com.grivetyglobals.invoiceiq.entity.User;
import com.grivetyglobals.invoiceiq.entity.hrms.*;
import com.grivetyglobals.invoiceiq.enums.DataScope;
import com.grivetyglobals.invoiceiq.exception.BusinessValidationException;
import com.grivetyglobals.invoiceiq.exception.ResourceNotFoundException;
import com.grivetyglobals.invoiceiq.repository.EmployeeRepository;
import com.grivetyglobals.invoiceiq.repository.OrganizationRepository;
import com.grivetyglobals.invoiceiq.repository.UserRepository;
import com.grivetyglobals.invoiceiq.repository.hrms.*;
import com.grivetyglobals.invoiceiq.security.SecurityUtils;
import com.grivetyglobals.invoiceiq.service.PermissionService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class HrmsExpenseClaimsService {

    private final ExpenseCategoryConfigRepository categoryRepository;
    private final ExpenseClaimTemplateRepository templateRepository;
    private final ExpenseClaimTemplateCategoryRepository templateCategoryRepository;
    private final ExpensePolicyRepository policyRepository;
    private final ReviewerAssignmentRepository reviewerAssignmentRepository;

    private final ExpenseClaimRepository claimRepository;
    private final ExpenseItemRepository itemRepository;
    private final ExpenseAdvanceRepository advanceRepository;
    private final ClaimBatchRepository batchRepository;
    private final ExpenseAuditLogRepository auditLogRepository;

    private final OrganizationRepository organizationRepository;
    private final EmployeeRepository employeeRepository;
    private final UserRepository userRepository;
    private final PermissionService permissionService;

    private boolean isOwnScopeOnly() {
        User currentUser = SecurityUtils.getCurrentUser();
        boolean isManagerOrAdmin = currentUser.getAuthorities().stream()
                .anyMatch(a -> "ROLE_SUPER_ADMIN".equals(a.getAuthority())
                        || "ROLE_ORG_ADMIN".equals(a.getAuthority())
                        || "ROLE_COMPANY_ADMIN".equals(a.getAuthority())
                        || "hrms.expense_claims.approve".equals(a.getAuthority())
                        || "hrms.expense_claims.manage".equals(a.getAuthority()));
        if (isManagerOrAdmin) return false;
        DataScope scope = permissionService.getDataScopeForPermission(currentUser, "hrms.expense_claims.view");
        return scope == null || scope == DataScope.OWN;
    }

    private Employee requireOwnEmployee() {
        User currentUser = SecurityUtils.getCurrentUser();
        return employeeRepository.findByUserId(currentUser.getId())
                .orElseThrow(() -> new BusinessValidationException("No employee profile is linked to your account."));
    }

    private void assertOrg(Organization entityOrg) {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        if (entityOrg == null || orgId == null || !entityOrg.getId().equals(orgId)) {
            throw new AccessDeniedException("Access Denied");
        }
    }

    private Organization getCurrentOrganization() {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        if (orgId == null) {
            throw new IllegalStateException("No organization context for the current user");
        }
        return organizationRepository.findById(orgId)
                .orElseThrow(() -> new RuntimeException("Organization not found"));
    }

    private void logAudit(String entityType, UUID entityId, String status, String action, String comment) {
        ExpenseAuditLog log = ExpenseAuditLog.builder()
                .organization(getCurrentOrganization())
                .entityType(entityType)
                .entityId(entityId)
                .status(status)
                .action(action)
                .comment(comment)
                .date(LocalDateTime.now())
                .build();
        auditLogRepository.save(log);
    }

    // ─────────────────────────────────────────────────────────
    // CATEGORIES
    // ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<ExpenseCategoryConfig> getCategories() {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        if (orgId == null) return List.of();
        return categoryRepository.findByOrganizationId(orgId);
    }

    @Transactional(readOnly = true)
    public ExpenseCategoryConfig getCategoryById(UUID id) {
        ExpenseCategoryConfig cat = categoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found"));
        assertOrg(cat.getOrganization());
        return cat;
    }

    @Transactional
    public ExpenseCategoryConfig createCategory(ExpenseCategoryConfig category) {
        category.setOrganization(getCurrentOrganization());
        if (category.getActive() == null) category.setActive(true);
        if (category.getReceiptRequired() == null) category.setReceiptRequired(false);
        return categoryRepository.save(category);
    }

    @Transactional
    public ExpenseCategoryConfig updateCategory(UUID id, ExpenseCategoryConfig updated) {
        ExpenseCategoryConfig cat = getCategoryById(id);
        cat.setCategory(updated.getCategory());
        cat.setGlCode(updated.getGlCode());
        cat.setReceiptRequired(updated.getReceiptRequired());
        cat.setMinReceiptAmount(updated.getMinReceiptAmount());
        if (updated.getActive() != null) cat.setActive(updated.getActive());
        return categoryRepository.save(cat);
    }

    @Transactional
    public void deleteCategory(UUID id) {
        getCategoryById(id);
        categoryRepository.deleteById(id);
    }

    // ─────────────────────────────────────────────────────────
    // TEMPLATES
    // ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<ExpenseClaimTemplate> getTemplates() {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        if (orgId == null) return List.of();
        return templateRepository.findByOrganizationId(orgId);
    }

    @Transactional(readOnly = true)
    public ExpenseClaimTemplate getTemplateById(UUID id) {
        ExpenseClaimTemplate tmpl = templateRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Template not found"));
        assertOrg(tmpl.getOrganization());
        return tmpl;
    }

    @Transactional
    public ExpenseClaimTemplate createTemplate(ExpenseClaimTemplate template, List<UUID> allowedCategoryIds) {
        template.setOrganization(getCurrentOrganization());
        if (template.getActive() == null) template.setActive(true);
        ExpenseClaimTemplate saved = templateRepository.save(template);

        if (allowedCategoryIds != null) {
            for (UUID catId : allowedCategoryIds) {
                ExpenseCategoryConfig cat = categoryRepository.findById(catId).orElse(null);
                if (cat != null && cat.getOrganization().getId().equals(saved.getOrganization().getId())) {
                    templateCategoryRepository.save(ExpenseClaimTemplateCategory.builder()
                            .template(saved)
                            .category(cat)
                            .build());
                }
            }
        }
        return saved;
    }

    @Transactional
    public ExpenseClaimTemplate updateTemplate(UUID id, ExpenseClaimTemplate updated, List<UUID> allowedCategoryIds) {
        ExpenseClaimTemplate tmpl = getTemplateById(id);
        tmpl.setTemplateName(updated.getTemplateName());
        tmpl.setDescription(updated.getDescription());
        if (updated.getActive() != null) tmpl.setActive(updated.getActive());
        ExpenseClaimTemplate saved = templateRepository.save(tmpl);

        if (allowedCategoryIds != null) {
            templateCategoryRepository.deleteByTemplateId(saved.getId());
            for (UUID catId : allowedCategoryIds) {
                ExpenseCategoryConfig cat = categoryRepository.findById(catId).orElse(null);
                if (cat != null && cat.getOrganization().getId().equals(saved.getOrganization().getId())) {
                    templateCategoryRepository.save(ExpenseClaimTemplateCategory.builder()
                            .template(saved)
                            .category(cat)
                            .build());
                }
            }
        }
        return saved;
    }

    @Transactional
    public void deleteTemplate(UUID id) {
        getTemplateById(id);
        templateCategoryRepository.deleteByTemplateId(id);
        templateRepository.deleteById(id);
    }

    // ─────────────────────────────────────────────────────────
    // POLICIES & REVIEWER ASSIGNMENTS
    // ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<ExpensePolicy> getPolicies() {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        if (orgId == null) return List.of();
        return policyRepository.findByOrganizationId(orgId);
    }

    @Transactional
    public ExpensePolicy createPolicy(ExpensePolicy policy) {
        policy.setOrganization(getCurrentOrganization());
        return policyRepository.save(policy);
    }

    @Transactional(readOnly = true)
    public List<ReviewerAssignment> getReviewerAssignments() {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        if (orgId == null) return List.of();
        return reviewerAssignmentRepository.findByOrganizationId(orgId);
    }

    @Transactional
    public ReviewerAssignment createReviewerAssignment(ReviewerAssignment assignment) {
        assignment.setOrganization(getCurrentOrganization());
        return reviewerAssignmentRepository.save(assignment);
    }

    // ─────────────────────────────────────────────────────────
    // CLAIMS & EXPENSE ITEMS
    // ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<ExpenseClaim> getClaims() {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        if (orgId == null) return List.of();
        if (isOwnScopeOnly()) {
            Employee own = requireOwnEmployee();
            return claimRepository.findByOrganizationId(orgId).stream()
                    .filter(c -> c.getEmployee() != null && own.getId().equals(c.getEmployee().getId()))
                    .toList();
        }
        return claimRepository.findByOrganizationId(orgId);
    }

    @Transactional(readOnly = true)
    public ExpenseClaim getClaimById(UUID id) {
        var claim = claimRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Claim not found"));
        assertOrg(claim.getOrganization());
        if (isOwnScopeOnly()) {
            Employee own = requireOwnEmployee();
            if (claim.getEmployee() == null || !own.getId().equals(claim.getEmployee().getId())) {
                throw new AccessDeniedException("Access Denied: You can only view your own expense claims.");
            }
        }
        return claim;
    }

    @Transactional
    public ExpenseClaim createClaim(ExpenseClaim claim) {
        Organization org = getCurrentOrganization();
        claim.setOrganization(org);
        if (isOwnScopeOnly() || claim.getEmployee() == null) {
            claim.setEmployee(requireOwnEmployee());
        } else {
            assertOrg(claim.getEmployee().getOrganization());
        }
        if (claim.getCurrency() == null || claim.getCurrency().isBlank()) {
            claim.setCurrency("INR");
        }
        if (claim.getStatus() == null) claim.setStatus("Draft");
        if (claim.getTotalClaimed() == null) claim.setTotalClaimed(BigDecimal.ZERO);
        if (claim.getApprovedAmount() == null) claim.setApprovedAmount(BigDecimal.ZERO);
        if (claim.getClaimNo() == null) {
            claim.setClaimNo("CLM-" + System.currentTimeMillis() % 100000);
        }
        ExpenseClaim saved = claimRepository.save(claim);
        logAudit("Claim", saved.getId(), saved.getStatus(), "Create", "Claim Envelope created");
        return saved;
    }

    @Transactional
    public ExpenseClaim createClaim(String title, String currency, String employeeId, String templateId) {
        ExpenseClaim claim = new ExpenseClaim();
        claim.setTitle(title);
        claim.setCurrency(currency != null && !currency.isBlank() ? currency : "INR");

        if (isOwnScopeOnly()) {
            claim.setEmployee(requireOwnEmployee());
        } else if (employeeId != null && !employeeId.isEmpty()) {
            Employee emp = employeeRepository.findById(UUID.fromString(employeeId))
                    .orElseThrow(() -> new ResourceNotFoundException("Employee not found: " + employeeId));
            assertOrg(emp.getOrganization());
            claim.setEmployee(emp);
        } else {
            claim.setEmployee(requireOwnEmployee());
        }

        if (templateId != null && !templateId.isEmpty()) {
            ExpenseClaimTemplate tmpl = getTemplateById(UUID.fromString(templateId));
            claim.setTemplate(tmpl);
        }

        return createClaim(claim);
    }

    @Transactional
    public ExpenseClaim updateClaim(UUID id, ExpenseClaim updated) {
        ExpenseClaim claim = getClaimById(id);
        claim.setTitle(updated.getTitle());
        claim.setCurrency(updated.getCurrency());
        if (updated.getTemplate() != null) claim.setTemplate(updated.getTemplate());
        return claimRepository.save(claim);
    }

    @Transactional
    public ExpenseClaim submitClaim(UUID id) {
        ExpenseClaim claim = getClaimById(id);
        claim.setStatus("Submitted");
        claim.setSubmittedOn(LocalDateTime.now());
        ExpenseClaim saved = claimRepository.save(claim);
        logAudit("Claim", saved.getId(), "Submitted", "Submit", "Claim submitted for approval");
        return saved;
    }

    @Transactional
    public ExpenseClaim approveClaim(UUID id, BigDecimal approvedAmount, String comment) {
        ExpenseClaim claim = getClaimById(id);
        claim.setStatus("Approved");
        if (approvedAmount != null) {
            claim.setApprovedAmount(approvedAmount);
        } else {
            claim.setApprovedAmount(claim.getTotalClaimed());
        }
        ExpenseClaim saved = claimRepository.save(claim);
        logAudit("Claim", saved.getId(), "Approved", "Approve", comment != null ? comment : "Claim approved");
        return saved;
    }

    @Transactional
    public ExpenseClaim rejectClaim(UUID id, String comment) {
        ExpenseClaim claim = getClaimById(id);
        claim.setStatus("Rejected");
        ExpenseClaim saved = claimRepository.save(claim);
        logAudit("Claim", saved.getId(), "Rejected", "Reject", comment != null ? comment : "Claim rejected");
        return saved;
    }

    @Transactional
    public ExpenseClaim sendBackClaim(UUID id, String comment) {
        ExpenseClaim claim = getClaimById(id);
        claim.setStatus("Sent Back");
        ExpenseClaim saved = claimRepository.save(claim);
        logAudit("Claim", saved.getId(), "Sent Back", "Send Back", comment != null ? comment : "Sent back for corrections");
        return saved;
    }

    @Transactional
    public void deleteClaim(UUID id) {
        getClaimById(id); // validates org + OWN scope
        itemRepository.deleteByClaimId(id);
        claimRepository.deleteById(id);
    }

    @Transactional(readOnly = true)
    public List<ExpenseItem> getClaimItems(UUID claimId) {
        getClaimById(claimId); // validates org + OWN scope
        return itemRepository.findByClaimId(claimId);
    }

    @Transactional
    public ExpenseItem addExpenseItem(UUID claimId, ExpenseItem item) {
        ExpenseClaim claim = getClaimById(claimId);
        item.setClaim(claim);
        ExpenseItem saved = itemRepository.save(item);
        recalculateClaimTotal(claimId);
        return saved;
    }

    @Transactional
    public void deleteExpenseItem(UUID claimId, UUID itemId) {
        getClaimById(claimId); // validates org + OWN scope
        itemRepository.deleteById(itemId);
        recalculateClaimTotal(claimId);
    }

    private void recalculateClaimTotal(UUID claimId) {
        List<ExpenseItem> items = itemRepository.findByClaimId(claimId);
        BigDecimal total = items.stream()
                .map(ExpenseItem::getClaimAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        ExpenseClaim claim = getClaimById(claimId);
        claim.setTotalClaimed(total);
        claimRepository.save(claim);
    }

    // ─────────────────────────────────────────────────────────
    // ADVANCES & BATCHES
    // ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<ExpenseAdvance> getAdvances() {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        if (orgId == null) return List.of();
        if (isOwnScopeOnly()) {
            Employee own = requireOwnEmployee();
            return advanceRepository.findByOrganizationId(orgId).stream()
                    .filter(a -> a.getEmployee() != null && own.getId().equals(a.getEmployee().getId()))
                    .toList();
        }
        return advanceRepository.findByOrganizationId(orgId);
    }

    @Transactional(readOnly = true)
    public ExpenseAdvance getAdvanceById(UUID id) {
        ExpenseAdvance advance = advanceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Advance not found"));
        assertOrg(advance.getOrganization());
        if (isOwnScopeOnly()) {
            Employee own = requireOwnEmployee();
            if (advance.getEmployee() == null || !own.getId().equals(advance.getEmployee().getId())) {
                throw new AccessDeniedException("Access Denied");
            }
        }
        return advance;
    }

    @Transactional
    public ExpenseAdvance createAdvance(ExpenseAdvance advance) {
        advance.setOrganization(getCurrentOrganization());
        if (isOwnScopeOnly() || advance.getEmployee() == null) {
            advance.setEmployee(requireOwnEmployee());
        }
        if (advance.getCurrency() == null || advance.getCurrency().isBlank()) {
            advance.setCurrency("INR");
        }
        if (advance.getStatus() == null) advance.setStatus("Pending");
        if (advance.getDisbursed() == null) advance.setDisbursed(false);
        if (advance.getOutstandingBalance() == null) advance.setOutstandingBalance(advance.getAmount());
        if (advance.getAdvanceNo() == null) {
            advance.setAdvanceNo("ADV-" + System.currentTimeMillis() % 10000);
        }
        ExpenseAdvance saved = advanceRepository.save(advance);
        logAudit("Advance", saved.getId(), saved.getStatus(), "Create", "Advance request created");
        return saved;
    }

    @Transactional
    public ExpenseAdvance updateAdvance(UUID id, ExpenseAdvance updated) {
        ExpenseAdvance advance = getAdvanceById(id);
        advance.setTripOrProject(updated.getTripOrProject());
        advance.setPurpose(updated.getPurpose());
        advance.setAmount(updated.getAmount());
        advance.setCurrency(updated.getCurrency());
        advance.setRequestedDate(updated.getRequestedDate());
        advance.setRequiredDate(updated.getRequiredDate());
        return advanceRepository.save(advance);
    }

    @Transactional
    public ExpenseAdvance approveAdvance(UUID id) {
        ExpenseAdvance advance = advanceRepository.findById(id).orElseThrow(() -> new RuntimeException("Advance not found"));
        if (!advance.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        advance.setStatus("Approved");
        ExpenseAdvance saved = advanceRepository.save(advance);
        logAudit("Advance", saved.getId(), "Approved", "Approve", "Advance approved");
        return saved;
    }

    @Transactional
    public ExpenseAdvance disburseAdvance(UUID id) {
        ExpenseAdvance advance = advanceRepository.findById(id).orElseThrow(() -> new RuntimeException("Advance not found"));
        if (!advance.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        advance.setStatus("Disbursed");
        advance.setDisbursed(true);
        ExpenseAdvance saved = advanceRepository.save(advance);
        logAudit("Advance", saved.getId(), "Disbursed", "Disburse", "Advance disbursed");
        return saved;
    }

    @Transactional(readOnly = true)
    public List<ClaimBatch> getBatches() {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        if (orgId == null) return List.of();
        return batchRepository.findByOrganizationId(orgId);
    }

    @Transactional(readOnly = true)
    public ClaimBatch getBatchById(UUID id) {
        ClaimBatch batch = batchRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Batch not found"));
        assertOrg(batch.getOrganization());
        return batch;
    }

    @Transactional
    public ClaimBatch createBatch(ClaimBatch batch) {
        batch.setOrganization(getCurrentOrganization());
        if (batch.getStatus() == null) batch.setStatus("Draft");
        if (batch.getBatchNo() == null) {
            batch.setBatchNo("BAT-" + System.currentTimeMillis() % 10000);
        }
        ClaimBatch saved = batchRepository.save(batch);
        logAudit("Batch", saved.getId(), saved.getStatus(), "Create", "Payment batch created");
        return saved;
    }

    @Transactional
    public ClaimBatch updateBatch(UUID id, ClaimBatch updated) {
        ClaimBatch batch = getBatchById(id);
        batch.setPayrollPeriod(updated.getPayrollPeriod());
        batch.setPaymentMethod(updated.getPaymentMethod());
        batch.setRemarks(updated.getRemarks());
        return batchRepository.save(batch);
    }

    @Transactional
    public ClaimBatch markBatchPaid(UUID id) {
        ClaimBatch batch = batchRepository.findById(id).orElseThrow(() -> new RuntimeException("Batch not found"));
        if (!batch.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        batch.setStatus("Paid");
        batch.setPaidOn(LocalDateTime.now());
        ClaimBatch saved = batchRepository.save(batch);
        logAudit("Batch", saved.getId(), "Paid", "Pay", "Batch marked as paid");
        return saved;
    }

    @Transactional(readOnly = true)
    public List<ExpenseAuditLog> getAuditLogs() {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        if (orgId == null) return List.of();
        return auditLogRepository.findByOrganizationId(orgId);
    }
}
