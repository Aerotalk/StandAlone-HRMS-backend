package com.grivetyglobals.invoiceiq.controller.hrms;

import com.grivetyglobals.invoiceiq.dto.hrms.PayrollRunDetailDto;
import com.grivetyglobals.invoiceiq.dto.hrms.PayrollVarianceDto;
import com.grivetyglobals.invoiceiq.entity.hrms.*;
import com.grivetyglobals.invoiceiq.service.hrms.HrmsPayrollService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/hrms/payroll")
@RequiredArgsConstructor
public class HrmsPayrollController {

    private final HrmsPayrollService hrmsPayrollService;
    private final com.grivetyglobals.invoiceiq.service.hrms.PayslipPdfService payslipPdfService;

    // â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    // PAY COMPONENTS
    // â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€

    @PreAuthorize("hasAnyAuthority('hrms.payroll.view', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @GetMapping("/pay-components")
    public ResponseEntity<List<PayComponent>> getPayComponents() {
        return ResponseEntity.ok(hrmsPayrollService.getPayComponents());
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @PostMapping("/pay-components")
    public ResponseEntity<PayComponent> createPayComponent(@RequestBody PayComponent component) {
        return ResponseEntity.ok(hrmsPayrollService.createPayComponent(component));
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @PutMapping("/pay-components/{id}")
    public ResponseEntity<PayComponent> updatePayComponent(@PathVariable UUID id, @RequestBody PayComponent component) {
        return ResponseEntity.ok(hrmsPayrollService.updatePayComponent(id, component));
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @DeleteMapping("/pay-components/{id}")
    public ResponseEntity<Void> deletePayComponent(@PathVariable UUID id) {
        hrmsPayrollService.deletePayComponent(id);
        return ResponseEntity.noContent().build();
    }

    // â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    // PAYSLIP TEMPLATES
    // â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€

    @PreAuthorize("hasAnyAuthority('hrms.payroll.view', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @GetMapping("/payslip-templates")
    public ResponseEntity<List<PayslipTemplate>> getPayslipTemplates() {
        return ResponseEntity.ok(hrmsPayrollService.getPayslipTemplates());
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @PostMapping("/payslip-templates")
    public ResponseEntity<PayslipTemplate> createPayslipTemplate(@RequestBody PayslipTemplate template) {
        return ResponseEntity.ok(hrmsPayrollService.createPayslipTemplate(template));
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @PutMapping("/payslip-templates/{id}")
    public ResponseEntity<PayslipTemplate> updatePayslipTemplate(@PathVariable UUID id, @RequestBody PayslipTemplate template) {
        return ResponseEntity.ok(hrmsPayrollService.updatePayslipTemplate(id, template));
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @DeleteMapping("/payslip-templates/{id}")
    public ResponseEntity<Void> deletePayslipTemplate(@PathVariable UUID id) {
        hrmsPayrollService.deletePayslipTemplate(id);
        return ResponseEntity.noContent().build();
    }

    // â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    // SALARY INPUTS & LOP
    // â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€

    @PreAuthorize("hasAnyAuthority('hrms.payroll.view', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @GetMapping("/salary-inputs")
    public ResponseEntity<List<SalaryInput>> getSalaryInputs(
            @RequestParam(required = false) String period,
            @RequestParam(required = false) UUID employeeId) {
        if (employeeId != null) {
            return ResponseEntity.ok(hrmsPayrollService.getSalaryInputsByEmployee(employeeId));
        }
        return ResponseEntity.ok(hrmsPayrollService.getSalaryInputs(period));
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @PostMapping("/salary-inputs")
    public ResponseEntity<SalaryInput> createSalaryInput(@RequestBody SalaryInput input) {
        return ResponseEntity.ok(hrmsPayrollService.createSalaryInput(input));
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @PutMapping("/salary-inputs/{id}")
    public ResponseEntity<SalaryInput> updateSalaryInput(@PathVariable UUID id, @RequestBody SalaryInput input) {
        return ResponseEntity.ok(hrmsPayrollService.updateSalaryInput(id, input));
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @DeleteMapping("/salary-inputs/{id}")
    public ResponseEntity<Void> deleteSalaryInput(@PathVariable UUID id) {
        hrmsPayrollService.deleteSalaryInput(id);
        return ResponseEntity.noContent().build();
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.view', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @GetMapping("/employee-lop")
    public ResponseEntity<List<EmployeeLOP>> getEmployeeLOPs(
            @RequestParam(required = false) String period,
            @RequestParam(required = false) UUID employeeId) {
        if (employeeId != null) {
            return ResponseEntity.ok(hrmsPayrollService.getEmployeeLOPsByEmployee(employeeId));
        }
        return ResponseEntity.ok(hrmsPayrollService.getEmployeeLOPs(period));
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @PostMapping("/employee-lop")
    public ResponseEntity<EmployeeLOP> createEmployeeLOP(@RequestBody EmployeeLOP lop) {
        return ResponseEntity.ok(hrmsPayrollService.createEmployeeLOP(lop));
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @PutMapping("/employee-lop/{id}")
    public ResponseEntity<EmployeeLOP> updateEmployeeLOP(@PathVariable UUID id, @RequestBody EmployeeLOP lop) {
        return ResponseEntity.ok(hrmsPayrollService.updateEmployeeLOP(id, lop));
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @DeleteMapping("/employee-lop/{id}")
    public ResponseEntity<Void> deleteEmployeeLOP(@PathVariable UUID id) {
        hrmsPayrollService.deleteEmployeeLOP(id);
        return ResponseEntity.noContent().build();
    }

    // â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    // SALARY HOLDS & STOPS
    // â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€

    @PreAuthorize("hasAnyAuthority('hrms.payroll.view', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @GetMapping("/salary-holds")
    public ResponseEntity<List<SalaryHold>> getSalaryHolds(@RequestParam(required = false) UUID employeeId) {
        if (employeeId != null) {
            return ResponseEntity.ok(hrmsPayrollService.getSalaryHoldsByEmployee(employeeId));
        }
        return ResponseEntity.ok(hrmsPayrollService.getSalaryHolds());
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @PostMapping("/salary-holds")
    public ResponseEntity<SalaryHold> createSalaryHold(@RequestBody SalaryHold hold) {
        return ResponseEntity.ok(hrmsPayrollService.createSalaryHold(hold));
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @PutMapping("/salary-holds/{id}")
    public ResponseEntity<SalaryHold> updateSalaryHold(@PathVariable UUID id, @RequestBody SalaryHold hold) {
        return ResponseEntity.ok(hrmsPayrollService.updateSalaryHold(id, hold));
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @DeleteMapping("/salary-holds/{id}")
    public ResponseEntity<Void> deleteSalaryHold(@PathVariable UUID id) {
        hrmsPayrollService.deleteSalaryHold(id);
        return ResponseEntity.noContent().build();
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.view', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @GetMapping("/salary-stops")
    public ResponseEntity<List<SalaryStop>> getSalaryStops(@RequestParam(required = false) UUID employeeId) {
        if (employeeId != null) {
            return ResponseEntity.ok(hrmsPayrollService.getSalaryStopsByEmployee(employeeId));
        }
        return ResponseEntity.ok(hrmsPayrollService.getSalaryStops());
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @PostMapping("/salary-stops")
    public ResponseEntity<SalaryStop> createSalaryStop(@RequestBody SalaryStop stop) {
        return ResponseEntity.ok(hrmsPayrollService.createSalaryStop(stop));
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @PutMapping("/salary-stops/{id}")
    public ResponseEntity<SalaryStop> updateSalaryStop(@PathVariable UUID id, @RequestBody SalaryStop stop) {
        return ResponseEntity.ok(hrmsPayrollService.updateSalaryStop(id, stop));
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @DeleteMapping("/salary-stops/{id}")
    public ResponseEntity<Void> deleteSalaryStop(@PathVariable UUID id) {
        hrmsPayrollService.deleteSalaryStop(id);
        return ResponseEntity.noContent().build();
    }

    // â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    // IT & FBP DECLARATIONS, REIMBURSEMENTS
    // â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€

    @PreAuthorize("hasAnyAuthority('hrms.payroll.view', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @GetMapping("/it-declarations")
    public ResponseEntity<List<ITDeclaration>> getITDeclarations(@RequestParam(required = false) UUID employeeId) {
        if (employeeId != null) {
            return ResponseEntity.ok(hrmsPayrollService.getITDeclarationsByEmployee(employeeId));
        }
        return ResponseEntity.ok(hrmsPayrollService.getITDeclarations());
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @PostMapping("/it-declarations")
    public ResponseEntity<ITDeclaration> createITDeclaration(@RequestBody ITDeclaration decl) {
        return ResponseEntity.ok(hrmsPayrollService.createITDeclaration(decl));
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @PutMapping("/it-declarations/{id}")
    public ResponseEntity<ITDeclaration> updateITDeclaration(@PathVariable UUID id, @RequestBody ITDeclaration decl) {
        return ResponseEntity.ok(hrmsPayrollService.updateITDeclaration(id, decl));
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @DeleteMapping("/it-declarations/{id}")
    public ResponseEntity<Void> deleteITDeclaration(@PathVariable UUID id) {
        hrmsPayrollService.deleteITDeclaration(id);
        return ResponseEntity.noContent().build();
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.view', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @GetMapping("/it-declarations/{id}/items")
    public ResponseEntity<List<ITDeclarationItem>> getITDeclarationItems(@PathVariable UUID id) {
        return ResponseEntity.ok(hrmsPayrollService.getITDeclarationItems(id));
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @PostMapping("/it-declarations/{id}/items")
    public ResponseEntity<ITDeclarationItem> addITDeclarationItem(@PathVariable UUID id, @RequestBody ITDeclarationItem item) {
        return ResponseEntity.ok(hrmsPayrollService.addITDeclarationItem(id, item));
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @DeleteMapping("/it-declarations/{id}/items/{itemId}")
    public ResponseEntity<Void> deleteITDeclarationItem(@PathVariable UUID id, @PathVariable UUID itemId) {
        hrmsPayrollService.deleteITDeclarationItem(id, itemId);
        return ResponseEntity.noContent().build();
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.view', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @GetMapping("/fbp-declarations")
    public ResponseEntity<List<FBPDeclaration>> getFBPDeclarations(@RequestParam(required = false) UUID employeeId) {
        if (employeeId != null) {
            return ResponseEntity.ok(hrmsPayrollService.getFBPDeclarationsByEmployee(employeeId));
        }
        return ResponseEntity.ok(hrmsPayrollService.getFBPDeclarations());
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @PostMapping("/fbp-declarations")
    public ResponseEntity<FBPDeclaration> createFBPDeclaration(@RequestBody FBPDeclaration decl) {
        return ResponseEntity.ok(hrmsPayrollService.createFBPDeclaration(decl));
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @PutMapping("/fbp-declarations/{id}")
    public ResponseEntity<FBPDeclaration> updateFBPDeclaration(@PathVariable UUID id, @RequestBody FBPDeclaration decl) {
        return ResponseEntity.ok(hrmsPayrollService.updateFBPDeclaration(id, decl));
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @DeleteMapping("/fbp-declarations/{id}")
    public ResponseEntity<Void> deleteFBPDeclaration(@PathVariable UUID id) {
        hrmsPayrollService.deleteFBPDeclaration(id);
        return ResponseEntity.noContent().build();
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.view', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @GetMapping("/fbp-declarations/{id}/items")
    public ResponseEntity<List<FBPDeclarationItem>> getFBPDeclarationItems(@PathVariable UUID id) {
        return ResponseEntity.ok(hrmsPayrollService.getFBPDeclarationItems(id));
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @PostMapping("/fbp-declarations/{id}/items")
    public ResponseEntity<FBPDeclarationItem> addFBPDeclarationItem(@PathVariable UUID id, @RequestBody FBPDeclarationItem item) {
        return ResponseEntity.ok(hrmsPayrollService.addFBPDeclarationItem(id, item));
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @DeleteMapping("/fbp-declarations/{id}/items/{itemId}")
    public ResponseEntity<Void> deleteFBPDeclarationItem(@PathVariable UUID id, @PathVariable UUID itemId) {
        hrmsPayrollService.deleteFBPDeclarationItem(id, itemId);
        return ResponseEntity.noContent().build();
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.view', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @GetMapping("/reimbursements")
    public ResponseEntity<List<ReimbursementClaim>> getReimbursementClaims(@RequestParam(required = false) UUID employeeId) {
        if (employeeId != null) {
            return ResponseEntity.ok(hrmsPayrollService.getReimbursementClaimsByEmployee(employeeId));
        }
        return ResponseEntity.ok(hrmsPayrollService.getReimbursementClaims());
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @PostMapping("/reimbursements")
    public ResponseEntity<ReimbursementClaim> createReimbursementClaim(@RequestBody ReimbursementClaim claim) {
        return ResponseEntity.ok(hrmsPayrollService.createReimbursementClaim(claim));
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @PutMapping("/reimbursements/{id}")
    public ResponseEntity<ReimbursementClaim> updateReimbursementClaim(@PathVariable UUID id, @RequestBody ReimbursementClaim claim) {
        return ResponseEntity.ok(hrmsPayrollService.updateReimbursementClaim(id, claim));
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @DeleteMapping("/reimbursements/{id}")
    public ResponseEntity<Void> deleteReimbursementClaim(@PathVariable UUID id) {
        hrmsPayrollService.deleteReimbursementClaim(id);
        return ResponseEntity.noContent().build();
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.run', 'hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @PutMapping("/reimbursements/{id}/approve")
    public ResponseEntity<ReimbursementClaim> approveReimbursementClaim(@PathVariable UUID id) {
        return ResponseEntity.ok(hrmsPayrollService.approveReimbursementClaim(id));
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @PutMapping("/reimbursements/{id}/reject")
    public ResponseEntity<ReimbursementClaim> rejectReimbursementClaim(@PathVariable UUID id) {
        return ResponseEntity.ok(hrmsPayrollService.rejectReimbursementClaim(id));
    }

    // â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    // PAYROLL RUNS & PROCESSING
    // â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€

    @PreAuthorize("hasAnyAuthority('hrms.payroll.view', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @GetMapping("/eligibility-check")
    public ResponseEntity<List<Map<String, Object>>> getPayrollEligibilityCheck() {
        return ResponseEntity.ok(hrmsPayrollService.getPayrollEligibilityCheck());
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.view', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @GetMapping("/runs")
    public ResponseEntity<List<PayrollRun>> getPayrollRuns() {
        return ResponseEntity.ok(hrmsPayrollService.getPayrollRuns());
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.view', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @GetMapping("/runs/{id}")
    public ResponseEntity<PayrollRun> getPayrollRunById(@PathVariable UUID id) {
        return ResponseEntity.ok(hrmsPayrollService.getPayrollRunById(id));
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.run', 'hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @PostMapping("/runs")
    public ResponseEntity<PayrollRun> createPayrollRun(@RequestBody PayrollRun run) {
        return ResponseEntity.ok(hrmsPayrollService.createPayrollRun(run));
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.run', 'hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @PostMapping("/runs/{id}/process")
    public ResponseEntity<PayrollRun> processPayrollRun(@PathVariable UUID id) {
        return ResponseEntity.ok(hrmsPayrollService.processPayrollRun(id));
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.run', 'hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @PutMapping("/runs/{id}/approve")
    public ResponseEntity<PayrollRun> approvePayrollRun(@PathVariable UUID id) {
        return ResponseEntity.ok(hrmsPayrollService.approvePayrollRun(id));
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.run', 'hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @PutMapping("/runs/{id}/return")
    public ResponseEntity<PayrollRun> returnPayrollRun(@PathVariable UUID id) {
        return ResponseEntity.ok(hrmsPayrollService.returnPayrollRun(id));
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.run', 'hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @PutMapping("/runs/{id}/payout")
    public ResponseEntity<PayrollRun> updatePayoutStatus(@PathVariable UUID id, @RequestBody Map<String, String> body) {
        String status = body.get("payoutStatus");
        return ResponseEntity.ok(hrmsPayrollService.updatePayoutStatus(id, status));
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.view', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @GetMapping("/runs/{id}/details")
    public ResponseEntity<List<PayrollRunDetailDto>> getPayrollRunDetails(@PathVariable UUID id) {
        return ResponseEntity.ok(hrmsPayrollService.getPayrollRunDetails(id));
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.view', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @GetMapping("/runs/{id}/variances")
    public ResponseEntity<List<PayrollVarianceDto>> getPayrollVariances(@PathVariable UUID id) {
        return ResponseEntity.ok(hrmsPayrollService.getPayrollVariances(id));
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/my-payslips")
    public ResponseEntity<List<Map<String, Object>>> getMyPayslips() {
        return ResponseEntity.ok(hrmsPayrollService.getMyPayslips());
    }

    /**
     * PayslipPdfService enforces strict ownership: caller must either own the payslip
     * or hold hrms.payroll.view / admin role.
     */
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/runs/details/{detailId}/payslip")
    public ResponseEntity<byte[]> generatePayslipPdf(@PathVariable UUID detailId) {
        byte[] pdf = payslipPdfService.generatePayslipPdf(detailId);
        return ResponseEntity.ok()
            .header("Content-Type", "application/pdf")
            .header("Content-Disposition", "attachment; filename=\"payslip.pdf\"")
            .body(pdf);
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.run', 'hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @PostMapping("/runs/{id}/reprocess")
    public ResponseEntity<PayrollRun> reprocessPayrollRun(@PathVariable UUID id) {
        return ResponseEntity.ok(hrmsPayrollService.processPayrollRun(id)); // processPayrollRun already deletes old details and re-runs
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.view', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @GetMapping("/runs/{id}/bank-export")
    public ResponseEntity<String> exportBankCSV(@PathVariable UUID id) {
        String csv = hrmsPayrollService.exportBankCSV(id);
        return ResponseEntity.ok()
            .header("Content-Disposition", "attachment; filename=\"bank_export_" + id + ".csv\"")
            .body(csv);
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.view', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @GetMapping("/dashboard-stats")
    public ResponseEntity<Map<String, Object>> getDashboardStats() {
        return ResponseEntity.ok(hrmsPayrollService.getDashboardStats());
    }

    // â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    // FINAL SETTLEMENTS
    // â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€

    @PreAuthorize("hasAnyAuthority('hrms.payroll.view', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @GetMapping("/final-settlements")
    public ResponseEntity<List<FinalSettlement>> getFinalSettlements() {
        return ResponseEntity.ok(hrmsPayrollService.getFinalSettlements());
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.run', 'hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @PostMapping("/final-settlements")
    public ResponseEntity<FinalSettlement> createFinalSettlement(@RequestBody FinalSettlement settlement) {
        return ResponseEntity.ok(hrmsPayrollService.createFinalSettlement(settlement));
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.run', 'hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @PostMapping("/final-settlements/{id}/process")
    public ResponseEntity<FinalSettlement> processFinalSettlement(@PathVariable UUID id) {
        return ResponseEntity.ok(hrmsPayrollService.processFinalSettlement(id));
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.view', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @GetMapping("/final-settlements/{id}/items")
    public ResponseEntity<List<FinalSettlementItem>> getFinalSettlementItems(@PathVariable UUID id) {
        return ResponseEntity.ok(hrmsPayrollService.getFinalSettlementItems(id));
    }

    @PreAuthorize("hasAnyAuthority('hrms.payroll.run', 'hrms.payroll.manage', 'ROLE_SUPER_ADMIN', 'ROLE_ORG_ADMIN', 'ROLE_COMPANY_ADMIN')")
    @PostMapping("/final-settlements/{id}/items")
    public ResponseEntity<FinalSettlementItem> addFinalSettlementItem(@PathVariable UUID id, @RequestBody FinalSettlementItem item) {
        return ResponseEntity.ok(hrmsPayrollService.addFinalSettlementItem(id, item));
    }
}
