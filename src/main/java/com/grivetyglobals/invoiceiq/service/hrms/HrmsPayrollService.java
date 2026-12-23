package com.grivetyglobals.invoiceiq.service.hrms;

import com.grivetyglobals.invoiceiq.entity.Employee;
import com.grivetyglobals.invoiceiq.entity.EmployeeBankAccount;
import com.grivetyglobals.invoiceiq.entity.EmployeeSalaryRevision;
import com.grivetyglobals.invoiceiq.entity.EmployeeStatutory;
import com.grivetyglobals.invoiceiq.entity.Organization;
import com.grivetyglobals.invoiceiq.entity.User;
import com.grivetyglobals.invoiceiq.entity.hrms.*;
import com.grivetyglobals.invoiceiq.exception.BusinessValidationException;
import com.grivetyglobals.invoiceiq.exception.ResourceNotFoundException;
import com.grivetyglobals.invoiceiq.repository.EmployeeRepository;
import com.grivetyglobals.invoiceiq.repository.OrganizationRepository;
import com.grivetyglobals.invoiceiq.repository.UserRepository;
import com.grivetyglobals.invoiceiq.repository.hrms.*;
import com.grivetyglobals.invoiceiq.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import com.grivetyglobals.invoiceiq.dto.hrms.PayrollRunDetailDto;
import com.grivetyglobals.invoiceiq.dto.hrms.PayrollVarianceDto;

@Service
@RequiredArgsConstructor
public class HrmsPayrollService {

    private final PayComponentRepository payComponentRepository;
    private final PayslipTemplateRepository payslipTemplateRepository;
    private final SalaryInputRepository salaryInputRepository;
    private final EmployeeLOPRepository employeeLOPRepository;
    private final SalaryHoldRepository salaryHoldRepository;
    private final SalaryStopRepository salaryStopRepository;

    private final ITDeclarationRepository itDeclarationRepository;
    private final ITDeclarationItemRepository itDeclarationItemRepository;
    private final ReimbursementClaimRepository reimbursementClaimRepository;
    private final FBPDeclarationRepository fbpDeclarationRepository;
    private final FBPDeclarationItemRepository fbpDeclarationItemRepository;

    private final PayrollRunRepository payrollRunRepository;
    private final PayrollRunDetailRepository payrollRunDetailRepository;
    private final FinalSettlementRepository finalSettlementRepository;
    private final FinalSettlementItemRepository finalSettlementItemRepository;

    private final OrganizationRepository organizationRepository;
    private final EmployeeRepository employeeRepository;
    private final com.grivetyglobals.invoiceiq.repository.EmployeeBankAccountRepository employeeBankAccountRepository;
    private final com.grivetyglobals.invoiceiq.repository.EmployeeStatutoryRepository employeeStatutoryRepository;
    private final com.grivetyglobals.invoiceiq.repository.EmployeeSalaryRevisionRepository employeeSalaryRevisionRepository;
    private final UserRepository userRepository;
    private final com.fasterxml.jackson.databind.ObjectMapper objectMapper;
    private final PayrollRunDetailComponentRepository payrollRunDetailComponentRepository;
    private final jakarta.persistence.EntityManager entityManager;
    private final PayrollCalculationEngine payrollCalculationEngine;

    private Organization getCurrentOrganization() {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        return organizationRepository.findById(orgId)
                .orElseThrow(() -> new RuntimeException("Organization not found"));
    }

    private String getFinancialYear(java.time.LocalDate date) {
        int year = date.getYear();
        if (date.getMonthValue() < 4) {
            return (year - 1) + "-" + year;
        } else {
            return year + "-" + (year + 1);
        }
    }

    // ─────────────────────────────────────────────────────────
    // PAY COMPONENTS
    // ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<PayComponent> getPayComponents() {
        return payComponentRepository.findByOrganizationId(SecurityUtils.getCurrentOrganizationId());
    }

    @Transactional
    public PayComponent createPayComponent(PayComponent component) {
        component.setOrganization(getCurrentOrganization());
        if (component.getActive() == null) component.setActive(true);
        return payComponentRepository.save(component);
    }

    @Transactional
    public PayComponent updatePayComponent(UUID id, PayComponent updated) {
        PayComponent comp = payComponentRepository.findById(id).orElseThrow(() -> new RuntimeException("Pay Component not found"));
        if (!comp.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        comp.setComponentName(updated.getComponentName());
        comp.setCode(updated.getCode());
        comp.setType(updated.getType());
        comp.setSubType(updated.getSubType());
        comp.setCalculationType(updated.getCalculationType());
        comp.setPercentageOf(updated.getPercentageOf());
        comp.setPercentageValue(updated.getPercentageValue());
        comp.setMaxLimit(updated.getMaxLimit());
        comp.setTaxable(updated.getTaxable());
        comp.setProRata(updated.getProRata());
        comp.setPartOfCTC(updated.getPartOfCTC());
        comp.setPartOfGross(updated.getPartOfGross());
        comp.setDisplayOrder(updated.getDisplayOrder());
        if (updated.getActive() != null) comp.setActive(updated.getActive());
        return payComponentRepository.save(comp);
    }

    @Transactional
    public void deletePayComponent(UUID id) {
        PayComponent comp = payComponentRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Pay Component not found"));
        if (!comp.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new AccessDeniedException("Access Denied");
        }
        payComponentRepository.deleteById(id);
    }

    // ─────────────────────────────────────────────────────────
    // PAYSLIP TEMPLATES
    // ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<PayslipTemplate> getPayslipTemplates() {
        return payslipTemplateRepository.findByOrganizationId(SecurityUtils.getCurrentOrganizationId());
    }

    @Transactional
    public PayslipTemplate createPayslipTemplate(PayslipTemplate template) {
        template.setOrganization(getCurrentOrganization());
        if (Boolean.TRUE.equals(template.getSetAsDefault())) {
            unsetOtherDefaultTemplates(template.getOrganization().getId());
        }
        return payslipTemplateRepository.save(template);
    }

    @Transactional
    public PayslipTemplate updatePayslipTemplate(UUID id, PayslipTemplate updated) {
        PayslipTemplate tmpl = payslipTemplateRepository.findById(id).orElseThrow(() -> new RuntimeException("Template not found"));
        if (!tmpl.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        tmpl.setTemplateName(updated.getTemplateName());
        tmpl.setLayoutHTML(updated.getLayoutHTML());
        tmpl.setPreviewImage(updated.getPreviewImage());
        tmpl.setSetAsDefault(updated.getSetAsDefault());
        
        if (Boolean.TRUE.equals(tmpl.getSetAsDefault())) {
            unsetOtherDefaultTemplates(tmpl.getOrganization().getId());
            tmpl.setSetAsDefault(true); // Ensure this one stays true
        }
        
        return payslipTemplateRepository.save(tmpl);
    }

    private void unsetOtherDefaultTemplates(UUID orgId) {
        List<PayslipTemplate> templates = payslipTemplateRepository.findByOrganizationId(orgId);
        for (PayslipTemplate t : templates) {
            if (Boolean.TRUE.equals(t.getSetAsDefault())) {
                t.setSetAsDefault(false);
                payslipTemplateRepository.save(t);
            }
        }
    }

    @Transactional
    public void deletePayslipTemplate(UUID id) {
        PayslipTemplate tmpl = payslipTemplateRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Template not found"));
        if (!tmpl.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new AccessDeniedException("Access Denied");
        }
        payslipTemplateRepository.deleteById(id);
    }

    // ─────────────────────────────────────────────────────────
    // SALARY INPUTS & LOP
    // ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<SalaryInput> getSalaryInputs(String period) {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        if (period != null && !period.isBlank()) {
            return salaryInputRepository.findByOrganizationIdAndPayrollPeriod(orgId, period);
        }
        return salaryInputRepository.findByOrganizationId(orgId);
    }

    @Transactional(readOnly = true)
    public List<SalaryInput> getSalaryInputsByEmployee(UUID employeeId) {
        return salaryInputRepository.findByOrganizationIdAndEmployeeId(SecurityUtils.getCurrentOrganizationId(), employeeId);
    }

    @Transactional
    public SalaryInput createSalaryInput(SalaryInput input) {
        input.setOrganization(getCurrentOrganization());
        return salaryInputRepository.save(input);
    }

    @Transactional
    public SalaryInput updateSalaryInput(UUID id, SalaryInput updated) {
        SalaryInput input = salaryInputRepository.findById(id).orElseThrow(() -> new RuntimeException("Salary Input not found"));
        if (!input.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        input.setPayComponent(updated.getPayComponent());
        input.setAmount(updated.getAmount());
        input.setInputType(updated.getInputType());
        input.setReason(updated.getReason());
        input.setRecurring(updated.getRecurring());
        input.setRecurringUntil(updated.getRecurringUntil());
        return salaryInputRepository.save(input);
    }

    @Transactional
    public void deleteSalaryInput(UUID id) {
        SalaryInput input = salaryInputRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Salary Input not found"));
        if (!input.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new AccessDeniedException("Access Denied");
        }
        salaryInputRepository.deleteById(id);
    }

    @Transactional(readOnly = true)
    public List<EmployeeLOP> getEmployeeLOPs(String period) {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        if (period != null && !period.isBlank()) {
            return employeeLOPRepository.findByOrganizationIdAndPayrollPeriod(orgId, period);
        }
        return employeeLOPRepository.findByOrganizationId(orgId);
    }

    @Transactional(readOnly = true)
    public List<EmployeeLOP> getEmployeeLOPsByEmployee(UUID employeeId) {
        return employeeLOPRepository.findByOrganizationIdAndEmployeeId(SecurityUtils.getCurrentOrganizationId(), employeeId);
    }

    @Transactional
    public EmployeeLOP createEmployeeLOP(EmployeeLOP lop) {
        lop.setOrganization(getCurrentOrganization());
        return employeeLOPRepository.save(lop);
    }

    @Transactional
    public EmployeeLOP updateEmployeeLOP(UUID id, EmployeeLOP updated) {
        EmployeeLOP lop = employeeLOPRepository.findById(id).orElseThrow(() -> new RuntimeException("LOP record not found"));
        if (!lop.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        lop.setLopDays(updated.getLopDays());
        lop.setSource(updated.getSource());
        lop.setReason(updated.getReason());
        return employeeLOPRepository.save(lop);
    }

    @Transactional
    public void deleteEmployeeLOP(UUID id) {
        EmployeeLOP lop = employeeLOPRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("LOP record not found"));
        if (!lop.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new AccessDeniedException("Access Denied");
        }
        employeeLOPRepository.deleteById(id);
    }

    // ─────────────────────────────────────────────────────────
    // SALARY HOLDS & STOPS
    // ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<SalaryHold> getSalaryHolds() {
        return salaryHoldRepository.findByOrganizationId(SecurityUtils.getCurrentOrganizationId());
    }

    @Transactional(readOnly = true)
    public List<SalaryHold> getSalaryHoldsByEmployee(UUID employeeId) {
        return salaryHoldRepository.findByOrganizationIdAndEmployeeId(SecurityUtils.getCurrentOrganizationId(), employeeId);
    }

    @Transactional
    public SalaryHold createSalaryHold(SalaryHold hold) {
        hold.setOrganization(getCurrentOrganization());
        if (hold.getActive() == null) hold.setActive(true);
        return salaryHoldRepository.save(hold);
    }

    @Transactional
    public SalaryHold updateSalaryHold(UUID id, SalaryHold updated) {
        SalaryHold hold = salaryHoldRepository.findById(id).orElseThrow(() -> new RuntimeException("Salary Hold not found"));
        if (!hold.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        hold.setHoldAmount(updated.getHoldAmount());
        hold.setReason(updated.getReason());
        if (updated.getActive() != null) hold.setActive(updated.getActive());
        return salaryHoldRepository.save(hold);
    }

    @Transactional
    public void deleteSalaryHold(UUID id) {
        SalaryHold hold = salaryHoldRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Salary Hold not found"));
        if (!hold.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new AccessDeniedException("Access Denied");
        }
        salaryHoldRepository.deleteById(id);
    }

    @Transactional(readOnly = true)
    public List<SalaryStop> getSalaryStops() {
        return salaryStopRepository.findByOrganizationId(SecurityUtils.getCurrentOrganizationId());
    }

    @Transactional(readOnly = true)
    public List<SalaryStop> getSalaryStopsByEmployee(UUID employeeId) {
        return salaryStopRepository.findByOrganizationIdAndEmployeeId(SecurityUtils.getCurrentOrganizationId(), employeeId);
    }

    @Transactional
    public SalaryStop createSalaryStop(SalaryStop stop) {
        stop.setOrganization(getCurrentOrganization());
        if (stop.getActive() == null) stop.setActive(true);
        return salaryStopRepository.save(stop);
    }

    @Transactional
    public SalaryStop updateSalaryStop(UUID id, SalaryStop updated) {
        SalaryStop stop = salaryStopRepository.findById(id).orElseThrow(() -> new RuntimeException("Salary Stop not found"));
        if (!stop.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        stop.setStopFromDate(updated.getStopFromDate());
        stop.setStopUntilDate(updated.getStopUntilDate());
        stop.setReason(updated.getReason());
        if (updated.getActive() != null) stop.setActive(updated.getActive());
        return salaryStopRepository.save(stop);
    }

    @Transactional
    public void deleteSalaryStop(UUID id) {
        SalaryStop stop = salaryStopRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Salary Stop not found"));
        if (!stop.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new AccessDeniedException("Access Denied");
        }
        salaryStopRepository.deleteById(id);
    }

    // ─────────────────────────────────────────────────────────
    // IT & FBP DECLARATIONS, REIMBURSEMENTS
    // ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<ITDeclaration> getITDeclarations() {
        return itDeclarationRepository.findByOrganizationId(SecurityUtils.getCurrentOrganizationId());
    }

    @Transactional(readOnly = true)
    public List<ITDeclaration> getITDeclarationsByEmployee(UUID employeeId) {
        return itDeclarationRepository.findByOrganizationIdAndEmployeeId(SecurityUtils.getCurrentOrganizationId(), employeeId);
    }

    @Transactional
    public ITDeclaration createITDeclaration(ITDeclaration decl) {
        Organization org = getCurrentOrganization();
        decl.setOrganization(org);
        // Enforce uniqueness: one declaration per employee per financial year
        if (decl.getEmployee() != null && decl.getFinancialYear() != null) {
            itDeclarationRepository.findByOrganizationIdAndEmployeeIdAndFinancialYear(
                org.getId(), decl.getEmployee().getId(), decl.getFinancialYear()
            ).ifPresent(existing -> {
                throw new IllegalStateException("An IT Declaration already exists for this employee for FY " + decl.getFinancialYear());
            });
        }
        return itDeclarationRepository.save(decl);
    }

    @Transactional
    public ITDeclaration updateITDeclaration(UUID id, ITDeclaration updated) {
        ITDeclaration decl = itDeclarationRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("IT Declaration not found"));
        if (!decl.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        if (updated.getTaxRegime() != null) decl.setTaxRegime(updated.getTaxRegime());
        if (updated.getFinancialYear() != null) decl.setFinancialYear(updated.getFinancialYear());
        return itDeclarationRepository.save(decl);
    }

    @Transactional
    public void deleteITDeclaration(UUID id) {
        ITDeclaration decl = itDeclarationRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("IT Declaration not found"));
        if (!decl.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        // Delete associated items first
        List<ITDeclarationItem> items = itDeclarationItemRepository.findByDeclarationId(id);
        itDeclarationItemRepository.deleteAll(items);
        itDeclarationRepository.deleteById(id);
    }

    @Transactional(readOnly = true)
    public List<ITDeclarationItem> getITDeclarationItems(UUID declarationId) {
        ITDeclaration decl = itDeclarationRepository.findById(declarationId).orElseThrow(() -> new ResourceNotFoundException("Declaration not found"));
        if (!decl.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new AccessDeniedException("Access Denied");
        }
        return itDeclarationItemRepository.findByDeclarationId(declarationId);
    }

    @Transactional
    public ITDeclarationItem addITDeclarationItem(UUID declarationId, ITDeclarationItem item) {
        ITDeclaration decl = itDeclarationRepository.findById(declarationId).orElseThrow(() -> new RuntimeException("Declaration not found"));
        if (!decl.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        item.setDeclaration(decl);
        return itDeclarationItemRepository.save(item);
    }

    @Transactional
    public void deleteITDeclarationItem(UUID declarationId, UUID itemId) {
        ITDeclaration decl = itDeclarationRepository.findById(declarationId).orElseThrow(() -> new RuntimeException("Declaration not found"));
        if (!decl.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        itDeclarationItemRepository.deleteById(itemId);
    }

    @Transactional(readOnly = true)
    public List<FBPDeclaration> getFBPDeclarations() {
        return fbpDeclarationRepository.findByOrganizationId(SecurityUtils.getCurrentOrganizationId());
    }

    @Transactional(readOnly = true)
    public List<FBPDeclaration> getFBPDeclarationsByEmployee(UUID employeeId) {
        return fbpDeclarationRepository.findByOrganizationIdAndEmployeeId(SecurityUtils.getCurrentOrganizationId(), employeeId);
    }

    @Transactional
    public FBPDeclaration createFBPDeclaration(FBPDeclaration decl) {
        Organization org = getCurrentOrganization();
        decl.setOrganization(org);
        if (decl.getEmployee() != null && decl.getFinancialYear() != null) {
            fbpDeclarationRepository.findByEmployeeIdAndFinancialYear(
                decl.getEmployee().getId(), decl.getFinancialYear()
            ).ifPresent(existing -> {
                throw new IllegalStateException("An FBP Declaration already exists for this employee for FY " + decl.getFinancialYear());
            });
        }
        return fbpDeclarationRepository.save(decl);
    }

    @Transactional
    public FBPDeclaration updateFBPDeclaration(UUID id, FBPDeclaration updated) {
        FBPDeclaration decl = fbpDeclarationRepository.findById(id).orElseThrow(() -> new RuntimeException("FBP Declaration not found"));
        if (!decl.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        if (updated.getFinancialYear() != null) decl.setFinancialYear(updated.getFinancialYear());
        return fbpDeclarationRepository.save(decl);
    }

    @Transactional
    public void deleteFBPDeclaration(UUID id) {
        FBPDeclaration decl = fbpDeclarationRepository.findById(id).orElseThrow(() -> new RuntimeException("FBP Declaration not found"));
        if (!decl.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        List<FBPDeclarationItem> items = fbpDeclarationItemRepository.findByDeclarationId(id);
        fbpDeclarationItemRepository.deleteAll(items);
        fbpDeclarationRepository.deleteById(id);
    }

    @Transactional(readOnly = true)
    public List<FBPDeclarationItem> getFBPDeclarationItems(UUID declarationId) {
        FBPDeclaration decl = fbpDeclarationRepository.findById(declarationId).orElseThrow(() -> new ResourceNotFoundException("Declaration not found"));
        if (!decl.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new AccessDeniedException("Access Denied");
        }
        return fbpDeclarationItemRepository.findByDeclarationId(declarationId);
    }

    @Transactional
    public FBPDeclarationItem addFBPDeclarationItem(UUID declarationId, FBPDeclarationItem item) {
        FBPDeclaration decl = fbpDeclarationRepository.findById(declarationId).orElseThrow(() -> new RuntimeException("Declaration not found"));
        if (!decl.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        item.setDeclaration(decl);
        return fbpDeclarationItemRepository.save(item);
    }

    @Transactional
    public void deleteFBPDeclarationItem(UUID declarationId, UUID itemId) {
        FBPDeclaration decl = fbpDeclarationRepository.findById(declarationId).orElseThrow(() -> new RuntimeException("Declaration not found"));
        if (!decl.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        fbpDeclarationItemRepository.deleteById(itemId);
    }

    @Transactional(readOnly = true)
    public List<ReimbursementClaim> getReimbursementClaims() {
        return reimbursementClaimRepository.findByOrganizationId(SecurityUtils.getCurrentOrganizationId());
    }

    @Transactional(readOnly = true)
    public List<ReimbursementClaim> getReimbursementClaimsByEmployee(UUID employeeId) {
        return reimbursementClaimRepository.findByOrganizationIdAndEmployeeId(SecurityUtils.getCurrentOrganizationId(), employeeId);
    }

    @Transactional
    public ReimbursementClaim createReimbursementClaim(ReimbursementClaim claim) {
        claim.setOrganization(getCurrentOrganization());
        if (claim.getStatus() == null) claim.setStatus("Pending");
        return reimbursementClaimRepository.save(claim);
    }

    @Transactional
    public ReimbursementClaim updateReimbursementClaim(UUID id, ReimbursementClaim updated) {
        ReimbursementClaim claim = reimbursementClaimRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Claim not found"));
        if (!claim.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        if (updated.getReimbursementType() != null) claim.setReimbursementType(updated.getReimbursementType());
        if (updated.getClaimPeriod() != null) claim.setClaimPeriod(updated.getClaimPeriod());
        if (updated.getClaimedAmount() != null) claim.setClaimedAmount(updated.getClaimedAmount());
        if (updated.getBillDate() != null) claim.setBillDate(updated.getBillDate());
        if (updated.getBillNumber() != null) claim.setBillNumber(updated.getBillNumber());
        if (updated.getRemarks() != null) claim.setRemarks(updated.getRemarks());
        return reimbursementClaimRepository.save(claim);
    }

    @Transactional
    public void deleteReimbursementClaim(UUID id) {
        ReimbursementClaim claim = reimbursementClaimRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Claim not found"));
        if (!claim.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        reimbursementClaimRepository.deleteById(id);
    }

    @Transactional
    public ReimbursementClaim approveReimbursementClaim(UUID id) {
        ReimbursementClaim claim = reimbursementClaimRepository.findById(id).orElseThrow(() -> new RuntimeException("Claim not found"));
        if (!claim.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        claim.setStatus("Approved");
        return reimbursementClaimRepository.save(claim);
    }

    @Transactional
    public ReimbursementClaim rejectReimbursementClaim(UUID id) {
        ReimbursementClaim claim = reimbursementClaimRepository.findById(id).orElseThrow(() -> new RuntimeException("Claim not found"));
        if (!claim.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        claim.setStatus("Rejected");
        return reimbursementClaimRepository.save(claim);
    }

    // ─────────────────────────────────────────────────────────
    // PAYROLL RUNS & PROCESSING
    // ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<PayrollRun> getPayrollRuns() {
        return payrollRunRepository.findByOrganizationId(SecurityUtils.getCurrentOrganizationId());
    }

    @Transactional(readOnly = true)
    public List<java.util.Map<String, Object>> getPayrollEligibilityCheck() {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        List<Employee> allEmployees = employeeRepository.searchAndFilterEmployees(orgId, null, null, "ACTIVE", null, null);

        List<EmployeeSalaryRevision> salaries = employeeSalaryRevisionRepository.findByOrganizationId(orgId);
        List<EmployeeBankAccount> banks = employeeBankAccountRepository.findByOrganizationId(orgId);
        List<EmployeeStatutory> statuaries = employeeStatutoryRepository.findByOrganizationId(orgId);

        java.util.Set<UUID> salEmpIds = salaries.stream()
                .filter(s -> s.getEmployee() != null && s.getAnnualCTC() != null && s.getAnnualCTC().compareTo(BigDecimal.ZERO) > 0)
                .map(s -> s.getEmployee().getId())
                .collect(java.util.stream.Collectors.toSet());
        java.util.Set<UUID> bankEmpIds = banks.stream().filter(b -> b.getEmployee() != null).map(b -> b.getEmployee().getId()).collect(java.util.stream.Collectors.toSet());
        java.util.Set<UUID> statEmpIds = statuaries.stream().filter(s -> s.getEmployee() != null).map(s -> s.getEmployee().getId()).collect(java.util.stream.Collectors.toSet());

        List<java.util.Map<String, Object>> missing = new java.util.ArrayList<>();
        for(Employee e : allEmployees) {
            if (e == null || e.getId() == null) continue;
            
            List<String> missingSteps = new java.util.ArrayList<>();
            if(!salEmpIds.contains(e.getId())) missingSteps.add("Salary Configuration");
            if(!bankEmpIds.contains(e.getId())) missingSteps.add("Bank Details");
            if(!statEmpIds.contains(e.getId())) missingSteps.add("Statutory Details");

            if(!missingSteps.isEmpty()) {
                java.util.Map<String, Object> map = new java.util.HashMap<>();
                map.put("id", e.getId());
                map.put("name", e.getFirstName() + " " + e.getLastName());
                map.put("empId", e.getEmployeeCode());
                map.put("missingSteps", missingSteps);
                missing.add(map);
            }
        }
        return missing;
    }

    @Transactional(readOnly = true)
    public PayrollRun getPayrollRunById(UUID id) {
        var payrollRun = payrollRunRepository.findById(id).orElseThrow(() -> new RuntimeException("Payroll Run not found"));
        if (!payrollRun.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        return payrollRun;
    }

    @Transactional
    public PayrollRun createPayrollRun(PayrollRun run) {
        run.setOrganization(getCurrentOrganization());
        if (run.getStatus() == null) run.setStatus("Draft");
        if (run.getPayoutStatus() == null) run.setPayoutStatus("Unpaid");
        return payrollRunRepository.save(run);
    }

    @Transactional
    public PayrollRun processPayrollRun(UUID id) {
        PayrollRun run = payrollRunRepository.findById(id).orElseThrow(() -> new RuntimeException("Payroll Run not found"));
        if (!run.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        
        // 1. Delete old details if re-processing
        List<PayrollRunDetail> oldDetails = payrollRunDetailRepository.findByPayrollRunId(id);
        if (!oldDetails.isEmpty()) {
            payrollRunDetailRepository.deleteAll(oldDetails);
        }

        // 2. Fetch all active employees for this organization (case-insensitive)
        List<Employee> allEmployees = employeeRepository.searchAndFilterEmployees(run.getOrganization().getId(), null, null, "ACTIVE", null, null);
        
        if (run.getEmployeeScope() != null) {
            if (run.getEmployeeScope().equals("Department") && run.getDepartment() != null) {
                allEmployees = allEmployees.stream()
                    .filter(e -> e.getDepartment() != null && e.getDepartment().getId().equals(run.getDepartment().getId()))
                    .toList();
            } else if (run.getEmployeeScope().equals("Selected Employees") && run.getSelectedEmployees() != null) {
                java.util.Set<UUID> selectedIds = run.getSelectedEmployees().stream().map(Employee::getId).collect(java.util.stream.Collectors.toSet());
                allEmployees = allEmployees.stream()
                    .filter(e -> selectedIds.contains(e.getId()))
                    .toList();
            }
        }

        BigDecimal totalGross = BigDecimal.ZERO;
        BigDecimal totalDeductions = BigDecimal.ZERO;
        BigDecimal totalNet = BigDecimal.ZERO;
        int processedCount = 0;
        
        List<UUID> empIds = allEmployees.stream().filter(e -> e != null && e.getId() != null).map(Employee::getId).toList();
        if (empIds.isEmpty()) {
            throw new BusinessValidationException("No active employees found in scope for this payroll run.");
        }

        String period = run.getPayrollPeriod();
        UUID orgId = run.getOrganization().getId();

        // Optimized Batch Fetches
        List<SalaryInput> allInputs = entityManager.createQuery(
                "SELECT s FROM SalaryInput s WHERE s.organization.id = :orgId AND s.payrollPeriod = :period AND s.employee.id IN :empIds", SalaryInput.class)
            .setParameter("orgId", orgId).setParameter("period", period).setParameter("empIds", empIds).getResultList();
            
        List<EmployeeLOP> allLops = entityManager.createQuery(
                "SELECT l FROM EmployeeLOP l WHERE l.organization.id = :orgId AND l.payrollPeriod = :period AND l.employee.id IN :empIds", EmployeeLOP.class)
            .setParameter("orgId", orgId).setParameter("period", period).setParameter("empIds", empIds).getResultList();
            
        List<EmployeeSalaryRevision> allRevisions = entityManager.createQuery(
                "SELECT r FROM EmployeeSalaryRevision r WHERE r.employee.organization.id = :orgId AND r.employee.id IN :empIds", EmployeeSalaryRevision.class)
            .setParameter("orgId", orgId).setParameter("empIds", empIds).getResultList();
            
        List<EmployeeStatutory> allStatuaries = entityManager.createQuery(
                "SELECT s FROM EmployeeStatutory s WHERE s.employee.organization.id = :orgId AND s.employee.id IN :empIds", EmployeeStatutory.class)
            .setParameter("orgId", orgId).setParameter("empIds", empIds).getResultList();
            
        List<SalaryStop> allStops = entityManager.createQuery(
                "SELECT s FROM SalaryStop s WHERE s.organization.id = :orgId AND s.employee.id IN :empIds AND s.active = true", SalaryStop.class)
            .setParameter("orgId", orgId).setParameter("empIds", empIds).getResultList();
            
        List<SalaryHold> allHolds = entityManager.createQuery(
                "SELECT h FROM SalaryHold h WHERE h.organization.id = :orgId AND h.payrollPeriod = :period AND h.employee.id IN :empIds AND h.active = true", SalaryHold.class)
            .setParameter("orgId", orgId).setParameter("period", period).setParameter("empIds", empIds).getResultList();
            
        List<ReimbursementClaim> allReimbursements = entityManager.createQuery(
                "SELECT r FROM ReimbursementClaim r WHERE r.organization.id = :orgId AND r.claimPeriod = :period AND r.employee.id IN :empIds AND r.status = 'Approved'", ReimbursementClaim.class)
            .setParameter("orgId", orgId).setParameter("period", period).setParameter("empIds", empIds).getResultList();

        java.time.LocalDate tempPeriodEnd;
        try {
            java.time.YearMonth ym = java.time.YearMonth.parse(run.getPayrollPeriod());
            tempPeriodEnd = ym.atEndOfMonth();
        } catch (Exception e) {
            tempPeriodEnd = java.time.LocalDate.now();
        }
        final java.time.LocalDate periodEnd = tempPeriodEnd;

        String currentFY = getFinancialYear(periodEnd);
        List<FBPDeclaration> allFbps = entityManager.createQuery(
                "SELECT f FROM FBPDeclaration f WHERE f.organization.id = :orgId AND f.financialYear = :fy AND f.employee.id IN :empIds", FBPDeclaration.class)
            .setParameter("orgId", orgId).setParameter("fy", currentFY).setParameter("empIds", empIds).getResultList();
            
        List<FBPDeclarationItem> allFbpItems = new ArrayList<>();
        if (!allFbps.isEmpty()) {
            List<UUID> fbpIds = allFbps.stream().map(FBPDeclaration::getId).toList();
            allFbpItems = entityManager.createQuery(
                    "SELECT i FROM FBPDeclarationItem i WHERE i.declaration.id IN :fbpIds", FBPDeclarationItem.class)
                .setParameter("fbpIds", fbpIds).getResultList();
        }

        for (Employee emp : allEmployees) {
            // Check if salary stopped
            boolean isStopped = allStops.stream().anyMatch(s -> s.getEmployee().getId().equals(emp.getId()));
            if (isStopped) continue;
            
            // Fetch revision
            EmployeeSalaryRevision revision = allRevisions.stream()
                .filter(r -> r.getEmployee().getId().equals(emp.getId()))
                .filter(r -> r.getEffectiveDate() != null && !r.getEffectiveDate().isAfter(periodEnd))
                .max(java.util.Comparator.comparing(EmployeeSalaryRevision::getEffectiveDate))
                .orElse(null);
                
            if (revision == null || revision.getAnnualCTC() == null) continue;
            
            EmployeeStatutory stat = allStatuaries.stream().filter(s -> s.getEmployee().getId().equals(emp.getId())).findFirst().orElse(null);
            List<SalaryInput> inputs = allInputs.stream().filter(s -> s.getEmployee().getId().equals(emp.getId())).toList();
            List<EmployeeLOP> lops = allLops.stream().filter(l -> l.getEmployee().getId().equals(emp.getId())).toList();
            List<ReimbursementClaim> reimbursements = allReimbursements.stream().filter(r -> r.getEmployee().getId().equals(emp.getId())).toList();
            SalaryHold hold = allHolds.stream().filter(h -> h.getEmployee().getId().equals(emp.getId())).findFirst().orElse(null);
            
            FBPDeclaration fbp = allFbps.stream().filter(f -> f.getEmployee().getId().equals(emp.getId())).findFirst().orElse(null);
            List<FBPDeclarationItem> fbpItems = new ArrayList<>();
            if (fbp != null) {
                fbpItems = allFbpItems.stream().filter(i -> i.getDeclaration().getId().equals(fbp.getId())).toList();
            }

            com.grivetyglobals.invoiceiq.dto.hrms.PayrollCalculationInput calcInput = com.grivetyglobals.invoiceiq.dto.hrms.PayrollCalculationInput.builder()
                .employee(emp)
                .salaryRevision(revision)
                .statutoryDetails(stat)
                .salaryInputs(inputs)
                .lopDays(lops)
                .reimbursements(reimbursements)
                .fbpItems(fbpItems)
                .activeHold(hold)
                .payrollPeriodEnd(periodEnd)
                .build();

            com.grivetyglobals.invoiceiq.dto.hrms.PayrollCalculationResult calcResult = payrollCalculationEngine.calculate(calcInput);

            PayrollRunDetail detail = new PayrollRunDetail();
            detail.setPayrollRun(run);
            detail.setEmployee(emp);
            detail.setBasicPay(calcResult.getBasicPay());
            detail.setHra(calcResult.getHra());
            detail.setSpecialAllowance(calcResult.getSpecialAllowance());
            detail.setPfDeduction(calcResult.getPfDeduction());
            detail.setEsiDeduction(calcResult.getEsiDeduction());
            detail.setTdsDeduction(calcResult.getTdsDeduction());
            detail.setProfessionalTax(calcResult.getProfessionalTax());
            detail.setGross(calcResult.getGross());
            detail.setTotalDeductions(calcResult.getTotalDeductions());
            detail.setNet(calcResult.getNet());
            detail.setLopDays(calcResult.getTotalLopDays());
            detail.setPayableDays(calcResult.getPayableDays());
            
            PayrollRunDetail savedDetail = payrollRunDetailRepository.save(detail);

            if (calcResult.getDetailComponents() != null) {
                for (PayrollRunDetailComponent c : calcResult.getDetailComponents()) {
                    c.setPayrollRunDetail(savedDetail);
                    payrollRunDetailComponentRepository.save(c);
                }
            }
            
            totalGross = totalGross.add(calcResult.getGross());
            totalDeductions = totalDeductions.add(calcResult.getTotalDeductions());
            totalNet = totalNet.add(calcResult.getNet());
            processedCount++;
        }

        if (processedCount == 0) {
            throw new BusinessValidationException(
                    "No eligible employees with active salary configuration found for payroll period "
                            + run.getPayrollPeriod() + ". Configure employee salary revisions before processing payroll.");
        }

        run.setStatus("Processed");
        run.setProcessedOn(LocalDateTime.now());
        run.setEmployeeCount(processedCount);
        run.setTotalGross(totalGross);
        run.setTotalDeductions(totalDeductions);
        run.setTotalNet(totalNet);
        return payrollRunRepository.save(run);
    }
    
    @Transactional(readOnly = true)
    public List<PayrollVarianceDto> getPayrollVariances(UUID runId) {
        PayrollRun run = payrollRunRepository.findById(runId).orElseThrow(() -> new ResourceNotFoundException("Payroll Run not found"));
        if (!run.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new AccessDeniedException("Access Denied");
        }
        
        // Find most recent prior Approved (or Processed) run excluding the current run itself
        PayrollRun prevRun = payrollRunRepository.findByOrganizationId(run.getOrganization().getId()).stream()
                .filter(r -> !r.getId().equals(run.getId()))
                .filter(r -> "Approved".equalsIgnoreCase(r.getStatus()) || "Processed".equalsIgnoreCase(r.getStatus()))
                .max(java.util.Comparator.comparing(
                        r -> r.getApprovedOn() != null ? r.getApprovedOn()
                                : (r.getProcessedOn() != null ? r.getProcessedOn() : LocalDateTime.MIN)))
                .orElse(null);

        String currLabel = run.getPayrollPeriod() != null ? run.getPayrollPeriod() : "Current";
        String prevLabel = prevRun != null && prevRun.getPayrollPeriod() != null ? prevRun.getPayrollPeriod() : "Previous";

        List<PayrollVarianceDto> variances = new ArrayList<>();
        if (prevRun == null) {
            return variances;
        }

        BigDecimal runGross = run.getTotalGross() != null ? run.getTotalGross() : BigDecimal.ZERO;
        BigDecimal prevGross = prevRun.getTotalGross() != null ? prevRun.getTotalGross() : BigDecimal.ZERO;
        BigDecimal grossDiff = runGross.subtract(prevGross);

        BigDecimal runDed = run.getTotalDeductions() != null ? run.getTotalDeductions() : BigDecimal.ZERO;
        BigDecimal prevDed = prevRun.getTotalDeductions() != null ? prevRun.getTotalDeductions() : BigDecimal.ZERO;
        BigDecimal dedDiff = runDed.subtract(prevDed);

        BigDecimal runNet = run.getTotalNet() != null ? run.getTotalNet() : BigDecimal.ZERO;
        BigDecimal prevNet = prevRun.getTotalNet() != null ? prevRun.getTotalNet() : BigDecimal.ZERO;
        BigDecimal netDiff = runNet.subtract(prevNet);

        variances.add(new PayrollVarianceDto("Gross Pay", 
            "₹" + prevGross, 
            "₹" + runGross, 
            (grossDiff.compareTo(BigDecimal.ZERO) >= 0 ? "+₹" : "-₹") + grossDiff.abs(), 
            "Salary Revisions / Headcount",
            prevLabel, currLabel));
            
        variances.add(new PayrollVarianceDto("Deductions", 
            "₹" + prevDed, 
            "₹" + runDed, 
            (dedDiff.compareTo(BigDecimal.ZERO) >= 0 ? "+₹" : "-₹") + dedDiff.abs(), 
            "PF / ESI / TDS / LOP",
            prevLabel, currLabel));
            
        variances.add(new PayrollVarianceDto("Net Pay", 
            "₹" + prevNet, 
            "₹" + runNet, 
            (netDiff.compareTo(BigDecimal.ZERO) >= 0 ? "+₹" : "-₹") + netDiff.abs(), 
            "Overall Net Change",
            prevLabel, currLabel));
            
        BigDecimal prevReimb = payrollRunDetailComponentRepository.getTotalReimbursementsByRunId(prevRun.getId());
        if (prevReimb == null) prevReimb = BigDecimal.ZERO;
        BigDecimal currReimb = payrollRunDetailComponentRepository.getTotalReimbursementsByRunId(run.getId());
        if (currReimb == null) currReimb = BigDecimal.ZERO;
        BigDecimal reimbDiff = currReimb.subtract(prevReimb);
        
        variances.add(new PayrollVarianceDto("Reimbursements",
            "₹" + prevReimb,
            "₹" + currReimb,
            (reimbDiff.compareTo(BigDecimal.ZERO) >= 0 ? "+₹" : "-₹") + reimbDiff.abs(),
            "Expense Claims",
            prevLabel, currLabel));

        return variances;
    }

    @Transactional
    public PayrollRun approvePayrollRun(UUID id) {
        PayrollRun run = payrollRunRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Payroll Run not found"));
        if (!run.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new AccessDeniedException("Access Denied");
        }
        run.setStatus("Approved");
        run.setApprovedOn(LocalDateTime.now());
        return payrollRunRepository.save(run);
    }

    @Transactional
    public PayrollRun returnPayrollRun(UUID id) {
        PayrollRun run = payrollRunRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Payroll Run not found"));
        if (!run.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new AccessDeniedException("Access Denied");
        }
        if ("Paid".equalsIgnoreCase(run.getPayoutStatus())) {
            throw new BusinessValidationException("Cannot return a payroll run that has already been paid.");
        }
        run.setStatus("Draft");
        return payrollRunRepository.save(run);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getMyPayslips() {
        User currentUser = SecurityUtils.getCurrentUser();
        Employee own = employeeRepository.findByUserId(currentUser.getId())
                .orElseThrow(() -> new BusinessValidationException("No employee profile is linked to your account."));
        return payrollRunDetailRepository.findByEmployeeIdOrderByPayrollRun_ProcessedOnDesc(own.getId()).stream()
                .filter(d -> d.getPayrollRun() != null && (
                        "Processed".equalsIgnoreCase(d.getPayrollRun().getStatus())
                                || "Approved".equalsIgnoreCase(d.getPayrollRun().getStatus())))
                .map(d -> {
                    Map<String, Object> m = new java.util.LinkedHashMap<>();
                    m.put("id", d.getId());
                    m.put("payrollRunId", d.getPayrollRun().getId());
                    m.put("payrollPeriod", d.getPayrollRun().getPayrollPeriod());
                    m.put("runStatus", d.getPayrollRun().getStatus());
                    m.put("payoutStatus", d.getPayrollRun().getPayoutStatus());
                    m.put("processedOn", d.getPayrollRun().getProcessedOn());
                    m.put("basicPay", d.getBasicPay());
                    m.put("hra", d.getHra());
                    m.put("specialAllowance", d.getSpecialAllowance());
                    m.put("gross", d.getGross());
                    m.put("totalDeductions", d.getTotalDeductions());
                    m.put("net", d.getNet());
                    m.put("payableDays", d.getPayableDays());
                    m.put("lopDays", d.getLopDays());
                    return m;
                })
                .toList();
    }

    @Transactional
    public PayrollRun updatePayoutStatus(UUID id, String status) {
        PayrollRun run = payrollRunRepository.findById(id).orElseThrow(() -> new RuntimeException("Payroll Run not found"));
        if (!run.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        run.setPayoutStatus(status);
        return payrollRunRepository.save(run);
    }

    @Transactional(readOnly = true)
    public List<PayrollRunDetailDto> getPayrollRunDetails(UUID runId) {
        getPayrollRunById(runId); // enforce org tenancy
        return payrollRunDetailRepository.findByPayrollRunId(runId).stream().map(d -> {
            List<PayrollRunDetailComponent> comps = payrollRunDetailComponentRepository.findByPayrollRunDetailId(d.getId());
            List<com.grivetyglobals.invoiceiq.dto.hrms.PayrollRunDetailComponentDto> compDtos = comps.stream().map(c -> 
                com.grivetyglobals.invoiceiq.dto.hrms.PayrollRunDetailComponentDto.builder()
                    .componentName(c.getComponentName())
                    .type(c.getType())
                    .amount(c.getAmount())
                    .build()
            ).toList();

            return PayrollRunDetailDto.builder()
                .id(d.getId())
                .employeeId(d.getEmployee().getId())
                .employeeName(d.getEmployee().getFirstName() + " " + d.getEmployee().getLastName())
                .employeeCode(d.getEmployee().getEmployeeCode())
                .departmentName(d.getEmployee().getDepartment() != null ? d.getEmployee().getDepartment().getDepartmentName() : null)
                .basicPay(d.getBasicPay())
                .hra(d.getHra())
                .specialAllowance(d.getSpecialAllowance())
                .gross(d.getGross())
                .pfDeduction(d.getPfDeduction())
                .esiDeduction(d.getEsiDeduction())
                .tdsDeduction(d.getTdsDeduction())
                .professionalTax(d.getProfessionalTax())
                .totalDeductions(d.getTotalDeductions())
                .net(d.getNet())
                .lopDays(d.getLopDays())
                .payableDays(d.getPayableDays())
                .components(compDtos)
                .build();
        }).toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getDashboardStats() {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        if (orgId == null) {
            throw new RuntimeException("Organization context is missing");
        }

        Map<String, Object> stats = new HashMap<>();
        
        List<PayrollRun> runs = payrollRunRepository.findByOrganizationId(orgId);
        long processedRuns = runs.stream().filter(r -> "Processed".equals(r.getStatus()) || "Approved".equals(r.getStatus())).count();
        BigDecimal totalPayrollCost = runs.stream().filter(r -> "Processed".equals(r.getStatus()) || "Approved".equals(r.getStatus()))
            .map(PayrollRun::getTotalGross)
            .filter(java.util.Objects::nonNull)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        
        long pendingSettlements = finalSettlementRepository.findByOrganizationId(orgId).stream()
            .filter(s -> "Draft".equals(s.getStatus()) || "Pending".equals(s.getStatus())).count();
            
        BigDecimal heldSalaries = salaryHoldRepository.findByOrganizationId(orgId).stream()
            .filter(h -> Boolean.TRUE.equals(h.getActive()))
            .map(SalaryHold::getHoldAmount)
            .filter(java.util.Objects::nonNull)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
            
        stats.put("processedRuns", processedRuns);
        stats.put("totalPayrollCost", totalPayrollCost);
        stats.put("pendingSettlements", pendingSettlements);
        stats.put("heldSalaries", heldSalaries);
        stats.put("activeEmployees", employeeRepository.searchAndFilterEmployees(orgId, null, null, "ACTIVE", null, null).size());
        
        return stats;
    }

    @Transactional(readOnly = true)
    public String exportBankCSV(UUID runId) {
        PayrollRun run = payrollRunRepository.findById(runId).orElseThrow(() -> new RuntimeException("Payroll Run not found"));
        if (!run.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        
        List<PayrollRunDetail> details = payrollRunDetailRepository.findByPayrollRunId(runId);
        StringBuilder csv = new StringBuilder();
        csv.append("Employee ID,Employee Name,Bank Account,IFSC,Net Amount\n");
        
        for (PayrollRunDetail detail : details) {
            List<EmployeeBankAccount> accounts = employeeBankAccountRepository.findByEmployeeId(detail.getEmployee().getId());
            EmployeeBankAccount account = accounts.isEmpty() ? null : accounts.get(0);
            
            String acc = account != null && account.getAccountNumber() != null ? account.getAccountNumber() : "N/A";
            String ifsc = account != null && account.getIfscCode() != null ? account.getIfscCode() : "N/A";
            csv.append(String.format("%s,%s %s,%s,%s,%.2f\n",
                detail.getEmployee().getEmployeeCode(),
                detail.getEmployee().getFirstName(),
                detail.getEmployee().getLastName(),
                acc,
                ifsc,
                detail.getNet()
            ));
        }
        return csv.toString();
    }

    // ─────────────────────────────────────────────────────────
    // FINAL SETTLEMENTS
    // ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<FinalSettlement> getFinalSettlements() {
        return finalSettlementRepository.findByOrganizationId(SecurityUtils.getCurrentOrganizationId());
    }

    @Transactional
    public FinalSettlement createFinalSettlement(FinalSettlement settlement) {
        settlement.setOrganization(getCurrentOrganization());
        if (settlement.getStatus() == null) settlement.setStatus("Draft");
        return finalSettlementRepository.save(settlement);
    }

    @Transactional
    public FinalSettlement processFinalSettlement(UUID id) {
        FinalSettlement settlement = finalSettlementRepository.findById(id).orElseThrow(() -> new RuntimeException("Settlement not found"));
        if (!settlement.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        settlement.setStatus("Processed");
        return finalSettlementRepository.save(settlement);
    }

    @Transactional(readOnly = true)
    public List<FinalSettlementItem> getFinalSettlementItems(UUID settlementId) {
        FinalSettlement settlement = finalSettlementRepository.findById(settlementId)
                .orElseThrow(() -> new ResourceNotFoundException("Settlement not found"));
        if (!settlement.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new AccessDeniedException("Access Denied");
        }
        return finalSettlementItemRepository.findBySettlementId(settlementId);
    }

    @Transactional
    public FinalSettlementItem addFinalSettlementItem(UUID settlementId, FinalSettlementItem item) {
        FinalSettlement settlement = finalSettlementRepository.findById(settlementId).orElseThrow(() -> new RuntimeException("Settlement not found"));
        if (!settlement.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        item.setSettlement(settlement);
        return finalSettlementItemRepository.save(item);
    }
}
