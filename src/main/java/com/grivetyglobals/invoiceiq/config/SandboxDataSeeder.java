package com.grivetyglobals.invoiceiq.config;

import com.grivetyglobals.invoiceiq.entity.*;
import com.grivetyglobals.invoiceiq.entity.hrms.LeaveBalance;
import com.grivetyglobals.invoiceiq.entity.hrms.LeaveType;
import com.grivetyglobals.invoiceiq.entity.hrms.PayComponent;
import com.grivetyglobals.invoiceiq.entity.hrms.Shift;
import com.grivetyglobals.invoiceiq.enums.DataScope;
import com.grivetyglobals.invoiceiq.repository.*;
import com.grivetyglobals.invoiceiq.repository.hrms.LeaveBalanceRepository;
import com.grivetyglobals.invoiceiq.repository.hrms.LeaveTypeRepository;
import com.grivetyglobals.invoiceiq.repository.hrms.PayComponentRepository;
import com.grivetyglobals.invoiceiq.repository.hrms.ShiftRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Lazy;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.*;

/**
 * AUD-006 & AUD-020:
 * Clean, idempotent Java seeder replacing hardcoded personal SQL migrations and lexicographical DatabaseSeeder.
 * Gated by APP_SEED_DEMO_DATA=true. Boots cleanly on an empty PostgreSQL database with ONLY Core + HRMS permissions,
 * 1 Demo Org, 1 Demo Company, Demo Admin & Employee accounts, and realistic HRMS sample records.
 */
@Slf4j
@Lazy(false)
@Component
@Order(20)
@RequiredArgsConstructor
public class SandboxDataSeeder implements ApplicationRunner {

    private final PermissionRepository permissionRepository;
    private final PermissionGroupRepository permissionGroupRepository;
    private final PermissionGroupMappingRepository permissionGroupMappingRepository;
    private final RoleRepository roleRepository;
    private final RolePermissionGroupRepository rolePermissionGroupRepository;
    private final OrganizationRepository organizationRepository;
    private final CompanyRepository companyRepository;
    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;
    private final DesignationRepository designationRepository;
    private final EmployeeRepository employeeRepository;
    private final ShiftRepository shiftRepository;
    private final LeaveTypeRepository leaveTypeRepository;
    private final LeaveBalanceRepository leaveBalanceRepository;
    private final PayComponentRepository payComponentRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.seed-demo-data:true}")
    private boolean seedDemoData;

    @Value("${app.demo-admin-password:HrmsAdmin@2026!}")
    private String demoAdminPassword;

    @Value("${app.demo-user-password:HrmsUser@2026!}")
    private String demoUserPassword;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!seedDemoData) {
            log.info("APP_SEED_DEMO_DATA=false; skipping sandbox demo seeding.");
            return;
        }
        if (organizationRepository.existsByOrganizationCode("DEMO-HRMS-ORG")) {
            log.info("Sandbox HRMS data already initialized; skipping.");
            return;
        }

        log.info("Seeding standalone HRMS permissions, roles, demo tenant, and sample records...");

        Map<String, Permission> perms = seedCoreAndHrmsPermissions();
        Map<String, PermissionGroup> groups = seedPermissionGroups(perms);

        Role superAdminRole = getOrCreateRole("ROLE_SUPER_ADMIN", true, "System Super Administrator");
        Role orgAdminRole = getOrCreateRole("ROLE_ORG_ADMIN", true, "Organization Administrator");
        Role companyAdminRole = getOrCreateRole("ROLE_COMPANY_ADMIN", true, "HRMS Company Administrator");
        Role employeeRole = getOrCreateRole("ROLE_EMPLOYEE", true, "Standard Employee");

        for (PermissionGroup g : groups.values()) {
            linkRoleGroup(superAdminRole, g, DataScope.GLOBAL);
            linkRoleGroup(orgAdminRole, g, DataScope.ORGANIZATION);
            if (!"Organization Management".equals(g.getGroupName())) {
                linkRoleGroup(companyAdminRole, g, DataScope.COMPANY);
            }
        }
        if (groups.containsKey("Employee Self-Service")) {
            linkRoleGroup(employeeRole, groups.get("Employee Self-Service"), DataScope.OWN);
        }

        Organization demoOrg = organizationRepository.save(Organization.builder()
                .organizationCode("DEMO-HRMS-ORG")
                .organizationName("Acme Workforce Holdings")
                .organizationEmail("orgadmin@demo-hrms.local")
                .organizationPassword(passwordEncoder.encode(demoAdminPassword))
                .legalName("Acme Workforce Holdings Pvt Ltd")
                .organizationType("PRIVATE_LIMITED")
                .industry("Enterprise SaaS")
                .status("ACTIVE")
                .build());

        Company demoCompany = companyRepository.save(Company.builder()
                .organization(demoOrg)
                .companyCode("ACME-HR-01")
                .companyName("Acme HR Solutions")
                .legalName("Acme HR Solutions Pvt Ltd")
                .email("hradmin@demo-hrms.local")
                .status("ACTIVE")
                .primaryColor("#2563eb")
                .secondaryColor("#1e40af")
                .sidebarColor("#0f172a")
                .build());

        // Demo Company Admin
        User adminUser = createUserIfMissing("HRMS Admin", "admin@demo-hrms.local", demoAdminPassword, demoOrg, demoCompany, List.of(companyAdminRole, orgAdminRole));
        // Demo Standard Employee
        User empUser = createUserIfMissing("Priya Nair", "employee@demo-hrms.local", demoUserPassword, demoOrg, demoCompany, List.of(employeeRole));

        // Sample Departments
        Department eng = departmentRepository.save(Department.builder()
                .organization(demoOrg).company(demoCompany)
                .departmentCode("DEPT-ENG").departmentName("Engineering")
                .description("Product Engineering & Security").build());
        Department hr = departmentRepository.save(Department.builder()
                .organization(demoOrg).company(demoCompany)
                .departmentCode("DEPT-HR").departmentName("People Operations")
                .description("HR, Payroll & Talent").build());
        Department ops = departmentRepository.save(Department.builder()
                .organization(demoOrg).company(demoCompany)
                .departmentCode("DEPT-OPS").departmentName("Operations")
                .description("Business & Compliance Operations").build());

        // Sample Designations
        Designation leadEng = designationRepository.save(Designation.builder()
                .organization(demoOrg).company(demoCompany)
                .designationCode("DES-SSE").designationName("Senior Software Engineer").build());
        Designation hrMgr = designationRepository.save(Designation.builder()
                .organization(demoOrg).company(demoCompany)
                .designationCode("DES-HRM").designationName("HR Manager").build());
        Designation analyst = designationRepository.save(Designation.builder()
                .organization(demoOrg).company(demoCompany)
                .designationCode("DES-OPS").designationName("Compliance Analyst").build());

        // Sample Employees
        List<Employee> seededEmployees = List.of(
                seedEmployee(demoOrg, demoCompany, adminUser, "EMP-0001", "Aarav", "Sharma", "admin@demo-hrms.local", hr, hrMgr),
                seedEmployee(demoOrg, demoCompany, empUser, "EMP-0002", "Priya", "Nair", "employee@demo-hrms.local", eng, leadEng),
                seedEmployee(demoOrg, demoCompany, null, "EMP-0003", "Rohan", "Verma", "rohan.verma@demo-hrms.local", eng, leadEng),
                seedEmployee(demoOrg, demoCompany, null, "EMP-0004", "Meera", "Iyer", "meera.iyer@demo-hrms.local", ops, analyst),
                seedEmployee(demoOrg, demoCompany, null, "EMP-0005", "Kabir", "Menon", "kabir.menon@demo-hrms.local", hr, hrMgr)
        );

        // Sample Shifts
        shiftRepository.save(Shift.builder()
                .organization(demoOrg).company(demoCompany)
                .shiftCode("SH-GEN").shiftName("General Day Shift")
                .startTime(LocalTime.of(9, 30)).endTime(LocalTime.of(18, 30))
                .graceTime(15).lateGraceMinutes(15).earlyExitGraceMinutes(10)
                .description("Standard 9:30 AM to 6:30 PM shift").build());
        shiftRepository.save(Shift.builder()
                .organization(demoOrg).company(demoCompany)
                .shiftCode("SH-FLX").shiftName("Flexible Hybrid Shift")
                .startTime(LocalTime.of(10, 0)).endTime(LocalTime.of(19, 0))
                .graceTime(30).lateGraceMinutes(30).earlyExitGraceMinutes(15)
                .description("Hybrid engineering shift").build());

        // Sample Leave Types
        LeaveType cl = leaveTypeRepository.save(LeaveType.builder()
                .organization(demoOrg).code("CL").name("Casual Leave").category("Paid")
                .active(true).requiresApproval(true).minimumDays(BigDecimal.valueOf(0.5)).color("#3b82f6").build());
        LeaveType sl = leaveTypeRepository.save(LeaveType.builder()
                .organization(demoOrg).code("SL").name("Sick Leave").category("Paid")
                .active(true).requiresApproval(true).minimumDays(BigDecimal.valueOf(0.5)).color("#ef4444").build());
        LeaveType el = leaveTypeRepository.save(LeaveType.builder()
                .organization(demoOrg).code("EL").name("Earned Leave").category("Paid")
                .active(true).requiresApproval(true).minimumDays(BigDecimal.ONE).color("#10b981").build());
        leaveTypeRepository.save(LeaveType.builder()
                .organization(demoOrg).code("LOP").name("Loss of Pay").category("Unpaid")
                .active(true).requiresApproval(true).minimumDays(BigDecimal.valueOf(0.5)).color("#64748b").build());

        // Seed annual leave balances for all demo employees
        int currentYear = java.time.LocalDate.now().getYear();
        for (Employee emp : seededEmployees) {
            seedLeaveBalance(emp, cl, currentYear, BigDecimal.valueOf(12));
            seedLeaveBalance(emp, sl, currentYear, BigDecimal.valueOf(10));
            seedLeaveBalance(emp, el, currentYear, BigDecimal.valueOf(15));
        }

        // Sample Pay Components
        payComponentRepository.save(PayComponent.builder()
                .organization(demoOrg).code("BASIC").componentName("Basic Salary")
                .type("Earning").calculationType("Percentage").percentageOf("CTC")
                .percentageValue(BigDecimal.valueOf(50)).taxable(true).proRata(true).build());
        payComponentRepository.save(PayComponent.builder()
                .organization(demoOrg).code("HRA").componentName("House Rent Allowance")
                .type("Earning").calculationType("Percentage").percentageOf("BASIC")
                .percentageValue(BigDecimal.valueOf(40)).taxable(true).proRata(true).build());
        payComponentRepository.save(PayComponent.builder()
                .organization(demoOrg).code("PF").componentName("Provident Fund")
                .type("Deduction").calculationType("Percentage").percentageOf("BASIC")
                .percentageValue(BigDecimal.valueOf(12)).taxable(false).proRata(true).build());

        log.info("Standalone HRMS sandbox seeding complete (demo admin: admin@demo-hrms.local, demo employee: employee@demo-hrms.local).");
    }

    private Employee seedEmployee(Organization org, Company company, User user, String code,
                                  String firstName, String lastName, String email, Department dept, Designation desig) {
        return employeeRepository.save(Employee.builder()
                .organization(org)
                .company(company)
                .user(user)
                .employeeCode(code)
                .firstName(firstName)
                .lastName(lastName)
                .workEmail(email)
                .department(dept)
                .designation(desig)
                .employmentStatus("ACTIVE")
                .build());
    }

    private void seedLeaveBalance(Employee emp, LeaveType leaveType, int year, BigDecimal granted) {
        leaveBalanceRepository.save(LeaveBalance.builder()
                .employee(emp)
                .leaveType(leaveType)
                .year(year)
                .openingBalance(BigDecimal.ZERO)
                .granted(granted)
                .availed(BigDecimal.ZERO)
                .encashed(BigDecimal.ZERO)
                .lapsed(BigDecimal.ZERO)
                .available(granted)
                .build());
    }

    private User createUserIfMissing(String username, String email, String rawPassword,
                                     Organization org, Company company, List<Role> roles) {
        return userRepository.findByEmail(email).orElseGet(() -> {
            User u = User.builder()
                    .username(username)
                    .email(email)
                    .password(passwordEncoder.encode(rawPassword))
                    .emailVerified(true)
                    .status("ACTIVE")
                    .organization(org)
                    .company(company)
                    .build();
            for (Role role : roles) {
                u.getUserRoles().add(UserRole.builder().user(u).role(role).company(company).build());
            }
            return userRepository.save(u);
        });
    }

    private Role getOrCreateRole(String name, boolean systemRole, String desc) {
        return roleRepository.findByRoleName(name).orElseGet(() ->
                roleRepository.save(Role.builder()
                        .roleName(name)
                        .systemRole(systemRole)
                        .description(desc)
                        .status("ACTIVE")
                        .build()));
    }

    private Map<String, Permission> seedCoreAndHrmsPermissions() {
        List<String[]> defs = List.of(
                new String[]{"org.create", "Create Organization", "Organization"},
                new String[]{"org.view", "View Organization", "Organization"},
                new String[]{"org.edit", "Edit Organization", "Organization"},
                new String[]{"org.delete", "Delete Organization", "Organization"},
                new String[]{"company.create", "Create Company", "Company"},
                new String[]{"company.view", "View Company", "Company"},
                new String[]{"company.edit", "Edit Company", "Company"},
                new String[]{"company.delete", "Delete Company", "Company"},
                new String[]{"user.create", "Create User", "Users"},
                new String[]{"user.view", "View Users", "Users"},
                new String[]{"user.edit", "Edit User", "Users"},
                new String[]{"user.delete", "Delete User", "Users"},
                new String[]{"role.create", "Create Role", "Roles"},
                new String[]{"role.view", "View Roles", "Roles"},
                new String[]{"role.edit", "Edit Role", "Roles"},
                new String[]{"role.delete", "Delete Role", "Roles"},
                new String[]{"role.assign", "Assign Role", "Roles"},
                new String[]{"permission.view", "View Permissions", "Roles"},
                new String[]{"setting.view", "View Settings", "Settings"},
                new String[]{"setting.edit", "Edit Settings", "Settings"},
                new String[]{"dashboard.view", "View Dashboard", "Dashboard"},
                new String[]{"audit.view", "View Audit Logs", "Compliance"},
                // HRMS Module Permissions ONLY
                new String[]{"employee.create", "Create Employee", "HRMS"},
                new String[]{"employee.view", "View Employee", "HRMS"},
                new String[]{"employee.edit", "Edit Employee", "HRMS"},
                new String[]{"employee.delete", "Delete Employee", "HRMS"},
                new String[]{"department.create", "Create Department", "HRMS"},
                new String[]{"department.view", "View Department", "HRMS"},
                new String[]{"department.edit", "Edit Department", "HRMS"},
                new String[]{"department.delete", "Delete Department", "HRMS"},
                new String[]{"designation.create", "Create Designation", "HRMS"},
                new String[]{"designation.view", "View Designation", "HRMS"},
                new String[]{"designation.edit", "Edit Designation", "HRMS"},
                new String[]{"designation.delete", "Delete Designation", "HRMS"},
                new String[]{"hrms.attendance.view", "View Attendance", "HRMS"},
                new String[]{"hrms.attendance.submit", "Submit Attendance", "HRMS"},
                new String[]{"hrms.attendance.manage", "Manage Attendance", "HRMS"},
                new String[]{"hrms.leave.view", "View Leaves", "HRMS"},
                new String[]{"hrms.leave.approve", "Approve Leaves", "HRMS"},
                new String[]{"hrms.payroll.view", "View Payroll", "HRMS"},
                new String[]{"hrms.payroll.run", "Run Payroll", "HRMS"},
                new String[]{"hrms.payroll.manage", "Manage Payroll", "HRMS"},
                new String[]{"hrms.expense_claims.view", "View Expense Claims", "HRMS"},
                new String[]{"hrms.expense_claims.submit", "Submit Expense Claims", "HRMS"},
                new String[]{"hrms.expense_claims.approve", "Approve Expense Claims", "HRMS"},
                new String[]{"hrms.expense_claims.manage", "Manage Expense Claims", "HRMS"},
                new String[]{"hrms.performance.view", "View Performance", "HRMS"},
                new String[]{"hrms.performance.self_review", "Submit Self Review", "HRMS"},
                new String[]{"hrms.performance.manage", "Manage Performance", "HRMS"}
        );
        Map<String, Permission> map = new LinkedHashMap<>();
        for (String[] d : defs) {
            Permission p = permissionRepository.findByPermissionKey(d[0]).orElseGet(() ->
                    permissionRepository.save(Permission.builder()
                            .permissionKey(d[0])
                            .permissionName(d[1])
                            .module(d[2])
                            .description(d[1])
                            .build()));
            map.put(d[0], p);
        }
        return map;
    }

    private Map<String, PermissionGroup> seedPermissionGroups(Map<String, Permission> perms) {
        Map<String, List<String>> groupDefs = new LinkedHashMap<>();
        groupDefs.put("Organization Management", List.of("org.create", "org.view", "org.edit", "org.delete"));
        groupDefs.put("Company Management", List.of("company.create", "company.view", "company.edit", "company.delete", "dashboard.view"));
        groupDefs.put("Role & User Management", List.of("user.create", "user.view", "user.edit", "user.delete", "role.create", "role.view", "role.edit", "role.delete", "role.assign", "permission.view"));
        groupDefs.put("Settings & Compliance", List.of("setting.view", "setting.edit", "audit.view"));
        groupDefs.put("HRMS Operations", List.of(
                "employee.create", "employee.view", "employee.edit", "employee.delete",
                "department.create", "department.view", "department.edit", "department.delete",
                "designation.create", "designation.view", "designation.edit", "designation.delete",
                "hrms.attendance.view", "hrms.attendance.submit", "hrms.attendance.manage",
                "hrms.leave.view", "hrms.leave.approve",
                "hrms.payroll.view", "hrms.payroll.run", "hrms.payroll.manage",
                "hrms.expense_claims.view", "hrms.expense_claims.submit", "hrms.expense_claims.approve", "hrms.expense_claims.manage",
                "hrms.performance.view", "hrms.performance.self_review", "hrms.performance.manage"
        ));
        groupDefs.put("Employee Self-Service", List.of(
                "employee.view", "hrms.attendance.view", "hrms.attendance.submit",
                "hrms.leave.view", "hrms.expense_claims.view", "hrms.expense_claims.submit",
                "hrms.performance.view", "hrms.performance.self_review"
        ));

        Map<String, PermissionGroup> result = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> entry : groupDefs.entrySet()) {
            PermissionGroup group = permissionGroupRepository.findByGroupName(entry.getKey()).orElseGet(() ->
                    permissionGroupRepository.save(PermissionGroup.builder()
                            .groupName(entry.getKey())
                            .description(entry.getKey())
                            .build()));
            for (String key : entry.getValue()) {
                Permission p = perms.get(key);
                if (p != null && permissionGroupMappingRepository.findByPermissionGroupIdAndPermissionId(group.getId(), p.getId()).isEmpty()) {
                    permissionGroupMappingRepository.save(PermissionGroupMapping.builder()
                            .permissionGroup(group)
                            .permission(p)
                            .build());
                }
            }
            result.put(entry.getKey(), group);
        }
        return result;
    }

    private void linkRoleGroup(Role role, PermissionGroup group, DataScope scope) {
        if (rolePermissionGroupRepository.findByRoleIdAndPermissionGroupId(role.getId(), group.getId()).isEmpty()) {
            rolePermissionGroupRepository.save(RolePermissionGroup.builder()
                    .role(role)
                    .permissionGroup(group)
                    .dataScope(scope)
                    .build());
        }
    }
}
