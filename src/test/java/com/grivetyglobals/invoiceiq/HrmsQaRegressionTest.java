package com.grivetyglobals.invoiceiq;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.grivetyglobals.invoiceiq.entity.Company;
import com.grivetyglobals.invoiceiq.entity.Employee;
import com.grivetyglobals.invoiceiq.entity.Organization;
import com.grivetyglobals.invoiceiq.entity.hrms.LeaveType;
import com.grivetyglobals.invoiceiq.repository.CompanyRepository;
import com.grivetyglobals.invoiceiq.repository.EmployeeRepository;
import com.grivetyglobals.invoiceiq.repository.OrganizationRepository;
import com.grivetyglobals.invoiceiq.repository.hrms.LeaveTypeRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.greaterThan;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * End-to-End QA Regression Test Suite covering the remediated HRMS defects
 * across Audit Logs, RBAC/DataScope.OWN, Leave, Expenses, Payroll, Performance,
 * Org Setup Uniqueness, and Employee Self-Service.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class HrmsQaRegressionTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private CompanyRepository companyRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private LeaveTypeRepository leaveTypeRepository;

    private Cookie loginCookie(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        Cookie cookie = result.getResponse().getCookie("access_token");
        assertThat(cookie).isNotNull();
        return cookie;
    }

    @Test
    void auditLogsWorkWithNullAndPartialFilters() throws Exception {
        Cookie admin = loginCookie("admin@demo-hrms.local", "HrmsAdmin@2026!");

        // #1: Unfiltered GET and filtered GET must both return 200 without JPQL untyped-null error
        mockMvc.perform(get("/api/admin/audit-logs").cookie(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());

        mockMvc.perform(get("/api/admin/audit-logs")
                        .param("action", "LOGIN")
                        .param("module", "AUTH")
                        .cookie(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());
    }

    @Test
    void usersListIncludesRolesSummaryAndDuplicateRolesAreRejected() throws Exception {
        Cookie admin = loginCookie("admin@demo-hrms.local", "HrmsAdmin@2026!");

        // #6 / #7: /api/admin/users exposes roles summary array
        MvcResult res = mockMvc.perform(get("/api/admin/users").cookie(admin))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode root = objectMapper.readTree(res.getResponse().getContentAsString());
        JsonNode users = root.has("content") ? root.get("content") : root;
        assertThat(users.isArray()).isTrue();
        assertThat(users.size()).isGreaterThan(0);
        assertThat(users.get(0).has("roles")).isTrue();
        assertThat(users.get(0).get("roles").isArray()).isTrue();
        assertThat(users.get(0).get("roles").size()).isGreaterThan(0);

        // #43: Duplicate role name rejected case-insensitively with 4xx
        String uniqueRole = "QA_Unique_Role_" + UUID.randomUUID().toString().substring(0, 6);
        mockMvc.perform(post("/api/admin/roles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Requested-With", "XMLHttpRequest")
                        .cookie(admin)
                        .content("{\"name\":\"" + uniqueRole + "\",\"description\":\"First\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/admin/roles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Requested-With", "XMLHttpRequest")
                        .cookie(admin)
                        .content("{\"name\":\"" + uniqueRole.toLowerCase() + "\",\"description\":\"Duplicate\"}"))
                .andExpect(status().is4xxClientError());
    }

    @Test
    void employeeDataScopeOwnEnforcedAndSelfServiceWorks() throws Exception {
        Cookie emp = loginCookie("employee@demo-hrms.local", "HrmsUser@2026!");
        Cookie admin = loginCookie("admin@demo-hrms.local", "HrmsAdmin@2026!");

        // #2 / #13: Employee sees only their own record in /api/admin/employees
        MvcResult empListRes = mockMvc.perform(get("/api/admin/employees").cookie(emp))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode empList = objectMapper.readTree(empListRes.getResponse().getContentAsString());
        assertThat(empList.isArray()).isTrue();
        assertThat(empList.size()).isEqualTo(1);
        String ownEmployeeId = empList.get(0).get("id").asText();

        // Find another employee and verify Employee gets 403 when requesting by ID
        MvcResult allEmpsRes = mockMvc.perform(get("/api/admin/employees").cookie(admin))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode allEmps = objectMapper.readTree(allEmpsRes.getResponse().getContentAsString());
        for (JsonNode node : allEmps) {
            if (!node.get("id").asText().equals(ownEmployeeId)) {
                mockMvc.perform(get("/api/admin/employees/" + node.get("id").asText()).cookie(emp))
                        .andExpect(status().isForbidden());
                break;
            }
        }

        // #36: Employee self-service profile update succeeds
        mockMvc.perform(put("/api/admin/employees/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Requested-With", "XMLHttpRequest")
                        .cookie(emp)
                        .content("{\"phone\":\"+91-9876543210\",\"bloodGroup\":\"O+\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phone").value("+91-9876543210"));

        // #28: Employee self-service payslips endpoint returns 200
        mockMvc.perform(get("/api/hrms/payroll/my-payslips").cookie(emp))
                .andExpect(status().isOk());
    }

    @Test
    void employeeCannotAccessAdminAttendanceExpenseOrPerformanceEndpoints() throws Exception {
        Cookie emp = loginCookie("employee@demo-hrms.local", "HrmsUser@2026!");

        // NEW-1: Employee blocked from creating leave types
        mockMvc.perform(post("/api/hrms/leave/types")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Requested-With", "XMLHttpRequest")
                        .cookie(emp)
                        .content("{\"name\":\"Hacked Leave\",\"code\":\"HACK\",\"type\":\"Paid\",\"annualAllocation\":99}"))
                .andExpect(status().isForbidden());

        // NEW-2: Employee blocked from creating expense reviewer assignments
        mockMvc.perform(post("/api/hrms/expense-claims/reviewer-assignments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Requested-With", "XMLHttpRequest")
                        .cookie(emp)
                        .content("{}"))
                .andExpect(status().isForbidden());

        // NEW-3: Employee blocked from manager reviews and calibration
        mockMvc.perform(get("/api/hrms/performance/reviews/manager").cookie(emp))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/hrms/performance/calibration").cookie(emp))
                .andExpect(status().isForbidden());
    }

    @Test
    void expenseClaimsListAndHolidayListAliasWork() throws Exception {
        Cookie admin = loginCookie("admin@demo-hrms.local", "HrmsAdmin@2026!");

        // #11: Expense claims GET returns 200 without EntityGraph 'project' error
        mockMvc.perform(get("/api/hrms/expense-claims/claims").cookie(admin))
                .andExpect(status().isOk());

        // #12: Holiday list accepts frontend alias "name"
        mockMvc.perform(post("/api/hrms/holidays/lists")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Requested-With", "XMLHttpRequest")
                        .cookie(admin)
                        .content("{\"name\":\"India 2026 Holidays\",\"year\":2026}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.holidayList").value("India 2026 Holidays"));
    }

    @Test
    void leaveValidationDurationAndBalanceChecksWork() throws Exception {
        Cookie emp = loginCookie("employee@demo-hrms.local", "HrmsUser@2026!");
        Organization org = organizationRepository.findByOrganizationCode("DEMO-HRMS-ORG").orElseThrow();
        List<LeaveType> types = leaveTypeRepository.findByOrganizationId(org.getId());
        LeaveType paidType = types.stream()
                .filter(t -> t.getCategory() == null || !"Unpaid".equalsIgnoreCase(t.getCategory()))
                .findFirst()
                .orElseThrow();

        // #8: toDate < fromDate MUST be rejected (422 BusinessValidationException)
        mockMvc.perform(post("/api/hrms/leave/applications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Requested-With", "XMLHttpRequest")
                        .cookie(emp)
                        .content("{\"leaveTypeId\":\"" + paidType.getId()
                                + "\",\"fromDate\":\"2026-08-15\",\"toDate\":\"2026-08-10\",\"reason\":\"Invalid range\"}"))
                .andExpect(status().isUnprocessableEntity());

        // #9: Paid leave requesting 60 days (far exceeding balance) MUST be rejected (422)
        mockMvc.perform(post("/api/hrms/leave/applications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Requested-With", "XMLHttpRequest")
                        .cookie(emp)
                        .content("{\"leaveTypeId\":\"" + paidType.getId()
                                + "\",\"fromDate\":\"2026-09-01\",\"toDate\":\"2026-10-30\",\"reason\":\"Too many days\"}"))
                .andExpect(status().isUnprocessableEntity());

        // #5 / #10: Valid 2-day Paid leave in current year succeeds and auto-calculates duration=2.0 + flat IDs
        LocalDate from = LocalDate.of(LocalDate.now().getYear(), 12, 28);
        LocalDate to = from.plusDays(1);
        mockMvc.perform(post("/api/hrms/leave/applications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Requested-With", "XMLHttpRequest")
                        .cookie(emp)
                        .content("{\"leaveTypeId\":\"" + paidType.getId()
                                + "\",\"fromDate\":\"" + from
                                + "\",\"toDate\":\"" + to
                                + "\",\"reason\":\"Planned vacation\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duration").value(2.0))
                .andExpect(jsonPath("$.employeeId").isNotEmpty())
                .andExpect(jsonPath("$.leaveTypeId").value(paidType.getId().toString()));
    }

    @Test
    void duplicateDepartmentCodeAndUnderageEmployeeAreRejected() throws Exception {
        Cookie admin = loginCookie("admin@demo-hrms.local", "HrmsAdmin@2026!");
        Organization org = organizationRepository.findByOrganizationCode("DEMO-HRMS-ORG").orElseThrow();
        Company company = companyRepository.findByOrganizationId(org.getId(), PageRequest.of(0, 10))
                .getContent().stream().findFirst().orElseThrow();

        // #22: Duplicate department code rejected with 400
        String deptCode = "QA-DEPT-" + UUID.randomUUID().toString().substring(0, 5);
        String deptBody = "{\"departmentName\":\"QA Engineering\",\"departmentCode\":\"" + deptCode
                + "\",\"companyId\":\"" + company.getId() + "\"}";
        mockMvc.perform(post("/api/admin/departments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Requested-With", "XMLHttpRequest")
                        .cookie(admin)
                        .content(deptBody))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/admin/departments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Requested-With", "XMLHttpRequest")
                        .cookie(admin)
                        .content("{\"departmentName\":\"QA Eng 2\",\"departmentCode\":\"" + deptCode.toLowerCase()
                                + "\",\"companyId\":\"" + company.getId() + "\"}"))
                .andExpect(status().is4xxClientError());

        // #41: Underage employee (DOB 10 years ago) rejected with 4xx
        String underageDob = LocalDate.now().minusYears(10).toString();
        String today = LocalDate.now().toString();
        mockMvc.perform(post("/api/admin/employees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Requested-With", "XMLHttpRequest")
                        .cookie(admin)
                        .content("{\"firstName\":\"Too\",\"lastName\":\"Young\",\"workEmail\":\"young@demo-hrms.local\","
                                + "\"companyId\":\"" + company.getId() + "\",\"dateOfBirth\":\"" + underageDob
                                + "\",\"joiningDate\":\"" + today + "\"}"))
                .andExpect(status().is4xxClientError());
    }

    @Test
    void performanceCycleValidationGoalWeightageAndSoftDeleteWork() throws Exception {
        Cookie admin = loginCookie("admin@demo-hrms.local", "HrmsAdmin@2026!");
        Organization org = organizationRepository.findByOrganizationCode("DEMO-HRMS-ORG").orElseThrow();
        Employee anyEmp = employeeRepository.findByOrganizationId(org.getId()).stream().findFirst().orElseThrow();

        // #49: Cycle without startDate/endDate rejected with 400
        mockMvc.perform(post("/api/hrms/performance/cycles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Requested-With", "XMLHttpRequest")
                        .cookie(admin)
                        .content("{\"name\":\"Missing Dates Cycle\",\"type\":\"Annual\"}"))
                .andExpect(status().isBadRequest());

        // Valid cycle computes real eligibleCount > 0
        MvcResult cycleRes = mockMvc.perform(post("/api/hrms/performance/cycles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Requested-With", "XMLHttpRequest")
                        .cookie(admin)
                        .content("{\"name\":\"QA Cycle 2026\",\"type\":\"Annual\",\"status\":\"Active\","
                                + "\"startDate\":\"2026-01-01\",\"endDate\":\"2026-12-31\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligibleCount").value(greaterThan(0)))
                .andReturn();
        String cycleId = objectMapper.readTree(cycleRes.getResponse().getContentAsString()).get("id").asText();

        // #46: Goal weightage > 100 rejected with 400
        mockMvc.perform(post("/api/hrms/performance/goals")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Requested-With", "XMLHttpRequest")
                        .cookie(admin)
                        .content("{\"title\":\"Impossible Goal\",\"employeeId\":\"" + anyEmp.getId()
                                + "\",\"cycleId\":\"" + cycleId + "\",\"weightage\":150}"))
                .andExpect(status().isBadRequest());

        // Valid goal creation & soft-delete (#51)
        MvcResult goalRes = mockMvc.perform(post("/api/hrms/performance/goals")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Requested-With", "XMLHttpRequest")
                        .cookie(admin)
                        .content("{\"title\":\"Ship QA Release\",\"employeeId\":\"" + anyEmp.getId()
                                + "\",\"cycleId\":\"" + cycleId + "\",\"weightage\":25}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.category").value("Strategic"))
                .andReturn();
        String goalId = objectMapper.readTree(goalRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(delete("/api/hrms/performance/goals/" + goalId)
                        .header("X-Requested-With", "XMLHttpRequest")
                        .cookie(admin))
                .andExpect(status().isNoContent());

        // Soft-deleted goal must NOT appear in active goals list (#51)
        MvcResult goalsListRes = mockMvc.perform(get("/api/hrms/performance/goals").cookie(admin))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(goalsListRes.getResponse().getContentAsString()).doesNotContain(goalId);
    }
}
