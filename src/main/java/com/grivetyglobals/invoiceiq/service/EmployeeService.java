package com.grivetyglobals.invoiceiq.service;

import com.grivetyglobals.invoiceiq.dto.EmployeeCreateRequest;
import com.grivetyglobals.invoiceiq.dto.EmployeeSelfUpdateRequest;
import com.grivetyglobals.invoiceiq.dto.EmployeeUpdateRequest;
import com.grivetyglobals.invoiceiq.entity.Department;
import com.grivetyglobals.invoiceiq.entity.Designation;
import com.grivetyglobals.invoiceiq.entity.Employee;
import com.grivetyglobals.invoiceiq.entity.Organization;
import com.grivetyglobals.invoiceiq.entity.User;
import com.grivetyglobals.invoiceiq.entity.Company;
import com.grivetyglobals.invoiceiq.enums.DataScope;
import com.grivetyglobals.invoiceiq.exception.BusinessValidationException;
import com.grivetyglobals.invoiceiq.exception.ResourceNotFoundException;
import com.grivetyglobals.invoiceiq.repository.DepartmentRepository;
import com.grivetyglobals.invoiceiq.repository.DesignationRepository;
import com.grivetyglobals.invoiceiq.repository.EmployeeRepository;
import com.grivetyglobals.invoiceiq.repository.OrganizationRepository;
import com.grivetyglobals.invoiceiq.repository.CompanyRepository;
import com.grivetyglobals.invoiceiq.repository.UserRepository;
import com.grivetyglobals.invoiceiq.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.time.LocalDate;
import java.time.Period;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Service class for managing employees.
 * Provides functionality for creating, retrieving, updating, deleting, and filtering employees.
 */
@Service
@RequiredArgsConstructor
public class EmployeeService {

    private final EmployeeRepository employeeRepository;
    private final OrganizationRepository organizationRepository;
    private final CompanyRepository companyRepository;
    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;
    private final DesignationRepository designationRepository;
    private final PermissionService permissionService;

    @Value("${app.min-working-age:18}")
    private int minWorkingAge;

    private String generateEmployeeCode(UUID organizationId) {
        long candidate = employeeRepository.countByOrganizationId(organizationId) + 1;
        String code = String.format("EMP-%04d", candidate);
        while (employeeRepository.existsByOrganizationIdAndEmployeeCode(organizationId, code)) {
            candidate++;
            code = String.format("EMP-%04d", candidate);
        }
        return code;
    }

    private void validateEmployeeDates(LocalDate dateOfBirth, LocalDate joiningDate) {
        LocalDate today = LocalDate.now();
        if (dateOfBirth != null) {
            if (!dateOfBirth.isBefore(today)) {
                throw new BusinessValidationException("Date of birth must be in the past.");
            }
            if (joiningDate != null && !dateOfBirth.isBefore(joiningDate)) {
                throw new BusinessValidationException("Date of birth must be earlier than the date of joining.");
            }
            LocalDate referenceDate = joiningDate != null ? joiningDate : today;
            int age = Period.between(dateOfBirth, referenceDate).getYears();
            if (age < minWorkingAge) {
                throw new BusinessValidationException(
                        "Employee must be at least " + minWorkingAge + " years old"
                                + (joiningDate != null ? " as of the joining date." : "."));
            }
        }
    }

    /**
     * Creates a new employee.
     * 
     * @param request the employee creation payload
     * @return the created Employee entity
     */
    @org.springframework.cache.annotation.CacheEvict(value = "employeesList", allEntries = true)
    @Transactional
    public Employee createEmployee(EmployeeCreateRequest request) {
        validateEmployeeDates(request.getDateOfBirth(), request.getJoiningDate());
        UUID currentOrgId = SecurityUtils.getCurrentOrganizationId();

        Organization organization = organizationRepository.findById(currentOrgId)
                .orElseThrow(() -> new RuntimeException("Organization not found"));

        User user = userRepository.findById(request.getUserId())
                .orElseThrow(() -> new RuntimeException("User not found"));

        Department department = null;
        if (request.getDepartmentId() != null) {
            department = departmentRepository.findById(request.getDepartmentId())
                    .orElseThrow(() -> new RuntimeException("Department not found"));
        }

        Designation designation = null;
        if (request.getDesignationId() != null) {
            designation = designationRepository.findById(request.getDesignationId())
                    .orElseThrow(() -> new RuntimeException("Designation not found"));
        }

        Employee reportingManager = null;
        if (request.getReportingManagerId() != null) {
            reportingManager = employeeRepository.findById(request.getReportingManagerId())
                    .orElseThrow(() -> new RuntimeException("Reporting Manager not found"));
        }

        UUID targetCompanyId = request.getCompanyId() != null
                ? request.getCompanyId()
                : SecurityUtils.getCurrentCompanyId();
        Company company = null;
        if (targetCompanyId != null) {
            company = companyRepository.findById(targetCompanyId).orElse(null);
        }

        Employee hrManager = null;
        if (request.getHrManagerId() != null) {
            hrManager = employeeRepository.findById(request.getHrManagerId())
                    .orElse(null); // non-mandatory
        }

        Employee employee = employeeRepository.findByUserId(request.getUserId()).orElse(new Employee());

        employee.setOrganization(organization);
        employee.setCompany(company);
        employee.setUser(user);
        
        if (employee.getEmployeeCode() == null) {
            employee.setEmployeeCode(generateEmployeeCode(organization.getId()));
        }
        
        employee.setFirstName(request.getFirstName());
        employee.setMiddleName(request.getMiddleName());
        employee.setLastName(request.getLastName());
        employee.setGender(request.getGender());
        employee.setDateOfBirth(request.getDateOfBirth());
        employee.setJoiningDate(request.getJoiningDate());
        employee.setDepartment(department);
        employee.setDesignation(designation);
        employee.setReportingManager(reportingManager);
        employee.setProfilePicture(request.getProfilePicture());
        employee.setEmploymentStatus(request.getEmploymentStatus());
        employee.setMaritalStatus(request.getMaritalStatus());
        employee.setBloodGroup(request.getBloodGroup());
        employee.setNationality(request.getNationality());
        employee.setEmploymentType(request.getEmploymentType());
        employee.setLocation(request.getLocation());
        employee.setGrade(request.getGrade());
        employee.setHrManager(hrManager);
        employee.setWeeklyOff(request.getWeeklyOff());
        employee.setFatherName(request.getFatherName());
        employee.setNoticePeriodDays(request.getNoticePeriodDays());
        employee.setAlternatePhone(request.getAlternatePhone());
        employee.setWorkEmail(request.getWorkEmail());
        employee.setPhone(request.getPhone());

        // Keep User entity in sync with work contact details
        if (request.getWorkEmail() != null && !request.getWorkEmail().isBlank()) {
            user.setEmail(request.getWorkEmail());
        }
        if (request.getPhone() != null && !request.getPhone().isBlank()) {
            user.setMobile(request.getPhone());
        }
        userRepository.save(user);

        return employeeRepository.save(employee);
    }

    /**
     * Retrieves an employee by their UUID.
     * Ensures the employee belongs to the current organization and company (if applicable).
     * 
     * @param employeeId the UUID of the employee
     * @return the Employee entity
     * @throws RuntimeException if the employee is not found or access is denied
     */
    public Employee getEmployeeById(UUID employeeId) {
        User currentUser = SecurityUtils.getCurrentUser();
        UUID currentOrgId = SecurityUtils.getCurrentOrganizationId();
        UUID currentCompanyId = SecurityUtils.getCurrentCompanyId();

        Employee employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));

        if (currentOrgId != null && !employee.getOrganization().getId().equals(currentOrgId)) {
            throw new AccessDeniedException("Access Denied: Employee belongs to another organization");
        }

        // Data scope check: if the user belongs to a specific company, they can only
        // view employees of that company
        if (currentCompanyId != null && employee.getCompany() != null
                && !employee.getCompany().getId().equals(currentCompanyId)) {
            throw new AccessDeniedException("Access Denied: Employee belongs to another company");
        }

        DataScope scope = permissionService.getDataScopeForPermission(currentUser, "employee.view");
        if (scope == DataScope.OWN) {
            if (employee.getUser() == null || !employee.getUser().getId().equals(currentUser.getId())) {
                throw new AccessDeniedException("Access Denied: You can only view your own employee record");
            }
        }

        return employee;
    }

    /**
     * Searches and filters employees based on department, status, and search term.
     * Enforces DataScope.OWN so regular employees only ever see their own record.
     * 
     * @param departmentId the optional department ID filter
     * @param status       the optional employment status filter
     * @param searchTerm   the optional search term (matches name, code, or email)
     * @return a list of Employee entities
     */
    @Transactional(readOnly = true)
    public List<Employee> searchAndFilterEmployees(UUID departmentId, String status, String searchTerm, String roleName) {
        User currentUser = SecurityUtils.getCurrentUser();
        DataScope scope = permissionService.getDataScopeForPermission(currentUser, "employee.view");
        if (scope == DataScope.OWN) {
            return employeeRepository.findByUserId(currentUser.getId())
                    .map(Collections::singletonList)
                    .orElse(Collections.emptyList());
        }

        UUID organizationId = SecurityUtils.getCurrentOrganizationId();
        UUID companyId = SecurityUtils.getCurrentCompanyId();
        String normalizedStatus = (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status.trim()))
                ? status.trim()
                : null;
        String normalizedKeyword = (searchTerm != null && !searchTerm.isBlank()) ? searchTerm.trim() : null;
        String normalizedRole = (roleName != null && !roleName.isBlank()) ? roleName.trim() : null;
        return employeeRepository.searchAndFilterEmployees(
                organizationId, companyId, departmentId, normalizedStatus, normalizedKeyword, normalizedRole);
    }

    /**
     * Retrieves the employee profile for a specific user email.
     * Links an existing unlinked employee with matching workEmail before creating a new record.
     * 
     * @param email the email of the user
     * @return the associated Employee entity
     */
    @org.springframework.cache.annotation.CacheEvict(value = "employeesList", allEntries = true)
    @Transactional
    public Employee getMyProfile(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        Optional<Employee> existing = employeeRepository.findByUserId(user.getId());
        if (existing.isPresent()) {
            return existing.get();
        }

        if (user.getOrganization() != null) {
            // Avoid duplicating an employee record that already exists with the same workEmail
            if (user.getEmail() != null && !user.getEmail().isBlank()) {
                Optional<Employee> byEmail = employeeRepository
                        .findFirstByOrganizationIdAndWorkEmailIgnoreCase(user.getOrganization().getId(), user.getEmail().trim());
                if (byEmail.isPresent() && byEmail.get().getUser() == null) {
                    Employee linked = byEmail.get();
                    linked.setUser(user);
                    if (linked.getCompany() == null && user.getCompany() != null) {
                        linked.setCompany(user.getCompany());
                    }
                    return employeeRepository.save(linked);
                }
            }

            String empCode = generateEmployeeCode(user.getOrganization().getId());

            String[] nameParts = user.getActualUsername() != null && !user.getActualUsername().isBlank()
                    ? user.getActualUsername().trim().split("\\s+", 2)
                    : new String[]{"User", "User"};
            String firstName = nameParts[0];
            String lastName = nameParts.length > 1 ? nameParts[1] : "-";

            Employee emp = Employee.builder()
                    .organization(user.getOrganization())
                    .company(user.getCompany())
                    .user(user)
                    .employeeCode(empCode)
                    .firstName(firstName)
                    .lastName(lastName)
                    .workEmail(user.getEmail())
                    .phone(user.getMobile())
                    .employmentStatus("ACTIVE")
                    .build();
            return employeeRepository.save(emp);
        }
        throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Employee profile not found and user has no organization context");
    }

    /**
     * Allows any authenticated employee to update safe personal profile fields on their own record.
     */
    @org.springframework.cache.annotation.CacheEvict(value = "employeesList", allEntries = true)
    @Transactional
    public Employee updateMyProfile(String email, EmployeeSelfUpdateRequest request) {
        Employee employee = getMyProfile(email);
        if (request.getPhone() != null) {
            employee.setPhone(request.getPhone().trim());
            if (employee.getUser() != null) {
                employee.getUser().setMobile(request.getPhone().trim());
                userRepository.save(employee.getUser());
            }
        }
        if (request.getAlternatePhone() != null) {
            employee.setAlternatePhone(request.getAlternatePhone().trim());
        }
        if (request.getMaritalStatus() != null) {
            employee.setMaritalStatus(request.getMaritalStatus().trim());
        }
        if (request.getBloodGroup() != null) {
            employee.setBloodGroup(request.getBloodGroup().trim());
        }
        if (request.getFatherName() != null) {
            employee.setFatherName(request.getFatherName().trim());
        }
        if (request.getProfilePicture() != null) {
            employee.setProfilePicture(request.getProfilePicture());
            if (employee.getUser() != null) {
                employee.getUser().setProfilePhotoId(request.getProfilePicture());
                userRepository.save(employee.getUser());
            }
        }
        return employeeRepository.save(employee);
    }

    /**
     * Updates an existing employee.
     * 
     * @param employeeId the UUID of the employee to update
     * @param request    the update payload
     * @return the updated Employee entity
     */
    @org.springframework.cache.annotation.CacheEvict(value = "employeesList", allEntries = true)
    @Transactional
    public Employee updateEmployee(UUID employeeId, EmployeeUpdateRequest request) {
        validateEmployeeDates(request.getDateOfBirth(), request.getJoiningDate());
        Employee employee = getEmployeeById(employeeId);

        Department department = null;
        if (request.getDepartmentId() != null) {
            department = departmentRepository.findById(request.getDepartmentId())
                    .orElseThrow(() -> new RuntimeException("Department not found"));
        }

        Designation designation = null;
        if (request.getDesignationId() != null) {
            designation = designationRepository.findById(request.getDesignationId())
                    .orElseThrow(() -> new RuntimeException("Designation not found"));
        }

        Employee reportingManager = null;
        if (request.getReportingManagerId() != null) {
            reportingManager = employeeRepository.findById(request.getReportingManagerId())
                    .orElseThrow(() -> new RuntimeException("Reporting Manager not found"));
        }

        Employee hrManager = null;
        if (request.getHrManagerId() != null) {
            hrManager = employeeRepository.findById(request.getHrManagerId())
                    .orElse(null);
        }

        if (request.getCompanyId() != null) {
            Company company = companyRepository.findById(request.getCompanyId()).orElse(null);
            employee.setCompany(company);
        }

        employee.setFirstName(request.getFirstName());
        employee.setMiddleName(request.getMiddleName());
        employee.setLastName(request.getLastName());
        employee.setGender(request.getGender());
        employee.setDateOfBirth(request.getDateOfBirth());
        employee.setJoiningDate(request.getJoiningDate());
        employee.setDepartment(department);
        employee.setDesignation(designation);
        employee.setReportingManager(reportingManager);
        employee.setProfilePicture(request.getProfilePicture());

        employee.setMaritalStatus(request.getMaritalStatus());
        employee.setBloodGroup(request.getBloodGroup());
        employee.setNationality(request.getNationality());
        employee.setEmploymentType(request.getEmploymentType());
        employee.setLocation(request.getLocation());
        employee.setGrade(request.getGrade());
        employee.setHrManager(hrManager);
        employee.setWeeklyOff(request.getWeeklyOff());
        employee.setFatherName(request.getFatherName());
        employee.setNoticePeriodDays(request.getNoticePeriodDays());
        employee.setAlternatePhone(request.getAlternatePhone());
        employee.setWorkEmail(request.getWorkEmail());
        employee.setPhone(request.getPhone());

        // Keep User entity in sync with work contact details
        if (employee.getUser() != null) {
            User linkedUser = employee.getUser();
            if (request.getWorkEmail() != null && !request.getWorkEmail().isBlank()) {
                String newEmail = request.getWorkEmail().trim();
                // Only update if the email has actually changed
                if (!newEmail.equalsIgnoreCase(linkedUser.getEmail())) {
                    // Ensure no other user already owns this email
                    boolean emailTaken = userRepository.existsByEmailIgnoreCaseAndIdNot(newEmail, linkedUser.getId());
                    if (emailTaken) {
                        throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                                "Email '" + newEmail + "' is already in use by another account.");
                    }
                    linkedUser.setEmail(newEmail);
                }
            }
            if (request.getPhone() != null && !request.getPhone().isBlank()) {
                linkedUser.setMobile(request.getPhone());
            }
            userRepository.save(linkedUser);
        }

        return employeeRepository.save(employee);
    }

    /**
     * Deletes an employee by their UUID.
     * 
     * @param employeeId the UUID of the employee to delete
     */
    @org.springframework.cache.annotation.CacheEvict(value = "employeesList", allEntries = true)
    @Transactional
    public void deleteEmployee(UUID employeeId) {
        Employee employee = getEmployeeById(employeeId);
        employeeRepository.delete(employee);
    }

    /**
     * Changes the employment status of an employee.
     * 
     * @param employeeId the UUID of the employee
     * @param status     the new employment status
     * @return the updated Employee entity
     */
    @org.springframework.cache.annotation.CacheEvict(value = "employeesList", allEntries = true)
    @Transactional
    public Employee changeEmploymentStatus(UUID employeeId, String status) {
        Employee employee = getEmployeeById(employeeId);
        employee.setEmploymentStatus(status);
        return employeeRepository.save(employee);
    }
}
