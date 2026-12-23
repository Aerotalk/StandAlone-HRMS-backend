package com.grivetyglobals.invoiceiq.service;

import com.grivetyglobals.invoiceiq.dto.DesignationRequest;
import com.grivetyglobals.invoiceiq.entity.Company;
import com.grivetyglobals.invoiceiq.entity.Designation;
import com.grivetyglobals.invoiceiq.entity.Organization;
import com.grivetyglobals.invoiceiq.repository.CompanyRepository;
import com.grivetyglobals.invoiceiq.repository.DesignationRepository;
import com.grivetyglobals.invoiceiq.repository.OrganizationRepository;
import com.grivetyglobals.invoiceiq.repository.RoleRepository;
import com.grivetyglobals.invoiceiq.entity.Role;
import com.grivetyglobals.invoiceiq.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Service class for managing designations (job titles).
 * Handles creation, retrieval, updating, and deletion of designations within an organization.
 */
@Service
@RequiredArgsConstructor
public class DesignationService {

    private final DesignationRepository designationRepository;
    private final OrganizationRepository organizationRepository;
    private final CompanyRepository companyRepository;
    private final RoleRepository roleRepository;

    /**
     * Creates a new designation.
     * 
     * @param request the designation data payload
     * @return the created Designation entity
     */
    @org.springframework.cache.annotation.CacheEvict(value = "designationsList", allEntries = true)
    @Transactional
    public Designation createDesignation(DesignationRequest request) {
        UUID currentOrgId = SecurityUtils.getCurrentOrganizationId();

        Organization organization = organizationRepository.findById(currentOrgId)
                .orElseThrow(() -> new RuntimeException("Organization not found"));

        // Company resolution: request.companyId (org admin dropdown) takes priority,
        // then fall back to the JWT-scoped companyId (company-level user)
        UUID resolvedCompanyId = request.getCompanyId() != null
                ? request.getCompanyId()
                : SecurityUtils.getCurrentCompanyId();

        Company company = null;
        if (resolvedCompanyId != null) {
            company = companyRepository.findById(resolvedCompanyId)
                    .orElseThrow(() -> new RuntimeException("Company not found"));
            // Tenancy guard: company must belong to this org
            if (!company.getOrganization().getId().equals(currentOrgId)) {
                throw new RuntimeException("Access Denied: Company belongs to another organization");
            }
        }

        String normalizedCode = request.getDesignationCode() != null ? request.getDesignationCode().trim() : "";
        if (normalizedCode.isEmpty()) {
            throw new com.grivetyglobals.invoiceiq.exception.BusinessValidationException("Designation code is required.");
        }
        if (designationRepository.existsDuplicateCode(currentOrgId, resolvedCompanyId, normalizedCode)) {
            throw new com.grivetyglobals.invoiceiq.exception.BusinessValidationException(
                    "A designation with code '" + normalizedCode + "' already exists.");
        }

        Role role = null;
        if (request.getRoleId() != null) {
            role = roleRepository.findById(request.getRoleId())
                    .orElseThrow(() -> new com.grivetyglobals.invoiceiq.exception.ResourceNotFoundException("Role not found"));
        }

        Designation designation = Designation.builder()
                .organization(organization)
                .company(company)
                .designationCode(normalizedCode)
                .designationName(request.getDesignationName() != null ? request.getDesignationName().trim() : null)
                .role(role)
                .description(request.getDescription())
                .build();

        return designationRepository.save(designation);
    }

    /**
     * Retrieves all designations for a specific company or the current JWT-scoped company.
     * 
     * @param companyId the optional company ID to filter by
     * @return a list of Designation entities
     */
    @org.springframework.cache.annotation.Cacheable(value = "designationsList", key = "T(com.grivetyglobals.invoiceiq.security.SecurityUtils).getCurrentOrganizationId() + '-' + (#companyId != null ? #companyId : T(com.grivetyglobals.invoiceiq.security.SecurityUtils).getCurrentCompanyId())")
    public List<Designation> getAllDesignations(UUID companyId) {
        UUID currentOrgId = SecurityUtils.getCurrentOrganizationId();
        UUID resolvedCompanyId = companyId != null ? companyId : SecurityUtils.getCurrentCompanyId();
        return designationRepository.findByOrganizationIdAndCompanyId(currentOrgId, resolvedCompanyId);
    }

    /**
     * Retrieves a specific designation by its UUID.
     * Ensures the designation belongs to the current organization.
     * 
     * @param id the UUID of the designation
     * @return the Designation entity
     * @throws RuntimeException if the designation is not found or access is denied
     */
    public Designation getDesignationById(UUID id) {
        UUID currentOrgId = SecurityUtils.getCurrentOrganizationId();
        UUID currentCompanyId = SecurityUtils.getCurrentCompanyId();

        Designation designation = designationRepository.findById(id)
                .orElseThrow(() -> new com.grivetyglobals.invoiceiq.exception.ResourceNotFoundException("Designation not found"));

        if (currentOrgId != null && !designation.getOrganization().getId().equals(currentOrgId)) {
            throw new org.springframework.security.access.AccessDeniedException("Access Denied: Designation belongs to another organization");
        }

        if (currentCompanyId != null && designation.getCompany() != null
                && !designation.getCompany().getId().equals(currentCompanyId)) {
            throw new org.springframework.security.access.AccessDeniedException("Access Denied: Designation belongs to another company");
        }

        return designation;
    }

    /**
     * Updates an existing designation.
     * 
     * @param id      the UUID of the designation to update
     * @param request the updated designation data payload
     * @return the updated Designation entity
     */
    @org.springframework.cache.annotation.CacheEvict(value = "designationsList", allEntries = true)
    @Transactional
    public Designation updateDesignation(UUID id, DesignationRequest request) {
        Designation designation = getDesignationById(id);

        String normalizedCode = request.getDesignationCode() != null ? request.getDesignationCode().trim() : "";
        if (normalizedCode.isEmpty()) {
            throw new com.grivetyglobals.invoiceiq.exception.BusinessValidationException("Designation code is required.");
        }
        UUID desigCompanyId = designation.getCompany() != null ? designation.getCompany().getId() : null;
        if (designationRepository.existsDuplicateCodeExcluding(designation.getOrganization().getId(), desigCompanyId, normalizedCode, id)) {
            throw new com.grivetyglobals.invoiceiq.exception.BusinessValidationException(
                    "A designation with code '" + normalizedCode + "' already exists.");
        }

        Role role = null;
        if (request.getRoleId() != null) {
            role = roleRepository.findById(request.getRoleId())
                    .orElseThrow(() -> new com.grivetyglobals.invoiceiq.exception.ResourceNotFoundException("Role not found"));
        }

        designation.setDesignationCode(normalizedCode);
        designation.setDesignationName(request.getDesignationName() != null ? request.getDesignationName().trim() : null);
        designation.setRole(role);
        designation.setDescription(request.getDescription());

        return designationRepository.save(designation);
    }

    /**
     * Deletes a designation by its UUID.
     * 
     * @param id the UUID of the designation to delete
     */
    @org.springframework.cache.annotation.CacheEvict(value = "designationsList", allEntries = true)
    @Transactional
    public void deleteDesignation(UUID id) {
        Designation designation = getDesignationById(id);
        designationRepository.delete(designation);
    }
}
