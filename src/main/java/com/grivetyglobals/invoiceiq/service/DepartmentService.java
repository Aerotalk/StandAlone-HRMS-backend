package com.grivetyglobals.invoiceiq.service;

import com.grivetyglobals.invoiceiq.dto.DepartmentRequest;
import com.grivetyglobals.invoiceiq.entity.Department;
import com.grivetyglobals.invoiceiq.entity.Organization;
import com.grivetyglobals.invoiceiq.repository.DepartmentRepository;
import com.grivetyglobals.invoiceiq.repository.OrganizationRepository;
import com.grivetyglobals.invoiceiq.repository.CompanyRepository;
import com.grivetyglobals.invoiceiq.security.SecurityUtils;
import com.grivetyglobals.invoiceiq.entity.Company;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Service class for managing departments.
 * Handles creation, retrieval, updating, and deletion of departments within an organization.
 */
@Service
@RequiredArgsConstructor
public class DepartmentService {

    private final DepartmentRepository departmentRepository;
    private final OrganizationRepository organizationRepository;
    private final CompanyRepository companyRepository;

    /**
     * Creates a new department.
     * 
     * @param request the department data payload
     * @return the created Department entity
     */
    @org.springframework.cache.annotation.CacheEvict(value = "departmentsList", allEntries = true)
    @Transactional
    public Department createDepartment(DepartmentRequest request) {
        UUID currentOrgId = SecurityUtils.getCurrentOrganizationId();
        if (currentOrgId == null) {
            throw new RuntimeException("Organization context is missing");
        }

        Organization organization = organizationRepository.findById(currentOrgId)
                .orElseThrow(() -> new RuntimeException("Organization not found"));

        Department parentDepartment = null;
        if (request.getParentDepartmentId() != null) {
            parentDepartment = departmentRepository.findById(request.getParentDepartmentId())
                    .orElseThrow(() -> new com.grivetyglobals.invoiceiq.exception.ResourceNotFoundException("Parent Department not found"));
            if (!parentDepartment.getOrganization().getId().equals(currentOrgId)) {
                throw new org.springframework.security.access.AccessDeniedException("Access Denied: Parent Department belongs to another organization");
            }
        }

        // Company resolution: request.companyId (org admin dropdown) takes priority,
        // then fall back to the JWT-scoped companyId (company-level user)
        UUID resolvedCompanyId = request.getCompanyId() != null
                ? request.getCompanyId()
                : SecurityUtils.getCurrentCompanyId();

        Company company = null;
        if (resolvedCompanyId != null) {
            company = companyRepository.findById(resolvedCompanyId)
                    .orElseThrow(() -> new com.grivetyglobals.invoiceiq.exception.ResourceNotFoundException("Company not found"));
            // Ensure the company belongs to this org (tenancy guard)
            if (!company.getOrganization().getId().equals(currentOrgId)) {
                throw new org.springframework.security.access.AccessDeniedException("Access Denied: Company belongs to another organization");
            }
        }

        String normalizedCode = request.getDepartmentCode() != null ? request.getDepartmentCode().trim() : "";
        if (normalizedCode.isEmpty()) {
            throw new com.grivetyglobals.invoiceiq.exception.BusinessValidationException("Department code is required.");
        }
        if (departmentRepository.existsDuplicateCode(currentOrgId, resolvedCompanyId, normalizedCode)) {
            throw new com.grivetyglobals.invoiceiq.exception.BusinessValidationException(
                    "A department with code '" + normalizedCode + "' already exists.");
        }

        Department department = Department.builder()
                .organization(organization)
                .company(company)
                .departmentCode(normalizedCode)
                .departmentName(request.getDepartmentName() != null ? request.getDepartmentName().trim() : null)
                .parentDepartment(parentDepartment)
                .description(request.getDescription())
                .build();

        return departmentRepository.save(department);
    }

    /**
     * Retrieves all departments for a specific company or the current JWT-scoped company.
     * 
     * @param companyId the optional company ID to filter by
     * @return a list of Department entities
     */
    @org.springframework.cache.annotation.Cacheable(value = "departmentsList", key = "T(com.grivetyglobals.invoiceiq.security.SecurityUtils).getCurrentOrganizationId() + '-' + (#companyId != null ? #companyId : T(com.grivetyglobals.invoiceiq.security.SecurityUtils).getCurrentCompanyId())")
    public List<Department> getAllDepartments(UUID companyId) {
        UUID currentOrgId = SecurityUtils.getCurrentOrganizationId();
        // companyId param (from query string) takes priority over JWT-scoped companyId
        UUID resolvedCompanyId = companyId != null ? companyId : SecurityUtils.getCurrentCompanyId();
        return departmentRepository.findByOrganizationIdAndCompanyId(currentOrgId, resolvedCompanyId);
    }

    /**
     * Retrieves a specific department by its UUID.
     * Ensures the department belongs to the current organization and (if scoped) company.
     * 
     * @param id the UUID of the department
     * @return the Department entity
     * @throws RuntimeException if the department is not found or access is denied
     */
    public Department getDepartmentById(UUID id) {
        UUID currentOrgId = SecurityUtils.getCurrentOrganizationId();
        UUID currentCompanyId = SecurityUtils.getCurrentCompanyId();

        Department department = departmentRepository.findById(id)
                .orElseThrow(() -> new com.grivetyglobals.invoiceiq.exception.ResourceNotFoundException("Department not found"));

        if (!department.getOrganization().getId().equals(currentOrgId)) {
            throw new org.springframework.security.access.AccessDeniedException("Access Denied: Department belongs to another organization");
        }

        if (currentCompanyId != null && department.getCompany() != null
                && !department.getCompany().getId().equals(currentCompanyId)) {
            throw new org.springframework.security.access.AccessDeniedException("Access Denied: Department belongs to another company");
        }

        return department;
    }

    /**
     * Updates an existing department.
     * 
     * @param id      the UUID of the department to update
     * @param request the updated department data payload
     * @return the updated Department entity
     */
    @org.springframework.cache.annotation.CacheEvict(value = "departmentsList", allEntries = true)
    @Transactional
    public Department updateDepartment(UUID id, DepartmentRequest request) {
        Department department = getDepartmentById(id);

        Department parentDepartment = null;
        if (request.getParentDepartmentId() != null) {
            if (request.getParentDepartmentId().equals(id)) {
                throw new com.grivetyglobals.invoiceiq.exception.BusinessValidationException("A department cannot be its own parent.");
            }
            parentDepartment = departmentRepository.findById(request.getParentDepartmentId())
                    .orElseThrow(() -> new com.grivetyglobals.invoiceiq.exception.ResourceNotFoundException("Parent Department not found"));
            if (!parentDepartment.getOrganization().getId().equals(department.getOrganization().getId())) {
                throw new org.springframework.security.access.AccessDeniedException("Access Denied: Parent Department belongs to another organization");
            }
        }

        String normalizedCode = request.getDepartmentCode() != null ? request.getDepartmentCode().trim() : "";
        if (normalizedCode.isEmpty()) {
            throw new com.grivetyglobals.invoiceiq.exception.BusinessValidationException("Department code is required.");
        }
        UUID deptCompanyId = department.getCompany() != null ? department.getCompany().getId() : null;
        if (departmentRepository.existsDuplicateCodeExcluding(department.getOrganization().getId(), deptCompanyId, normalizedCode, id)) {
            throw new com.grivetyglobals.invoiceiq.exception.BusinessValidationException(
                    "A department with code '" + normalizedCode + "' already exists.");
        }

        department.setDepartmentCode(normalizedCode);
        department.setDepartmentName(request.getDepartmentName() != null ? request.getDepartmentName().trim() : null);
        department.setParentDepartment(parentDepartment);
        department.setDescription(request.getDescription());

        return departmentRepository.save(department);
    }

    /**
     * Deletes a department by its UUID.
     * 
     * @param id the UUID of the department to delete
     */
    @org.springframework.cache.annotation.CacheEvict(value = "departmentsList", allEntries = true)
    @Transactional
    public void deleteDepartment(UUID id) {
        Department department = getDepartmentById(id);
        departmentRepository.delete(department);
    }
}
