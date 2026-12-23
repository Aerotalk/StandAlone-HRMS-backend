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
import com.grivetyglobals.invoiceiq.service.PermissionService;
import org.springframework.security.access.AccessDeniedException;
import com.grivetyglobals.invoiceiq.repository.hrms.ShiftRepository;
import com.grivetyglobals.invoiceiq.repository.hrms.ShiftRotationPatternRepository;
import com.grivetyglobals.invoiceiq.repository.hrms.ShiftRosterRepository;
import com.grivetyglobals.invoiceiq.repository.hrms.HolidayListRepository;
import com.grivetyglobals.invoiceiq.repository.hrms.HolidayRepository;
import com.grivetyglobals.invoiceiq.repository.hrms.AttendanceSchemeRepository;
import com.grivetyglobals.invoiceiq.repository.hrms.IpMappingRepository;
import com.grivetyglobals.invoiceiq.repository.hrms.LockConfigurationRepository;
import com.grivetyglobals.invoiceiq.repository.hrms.LeaveTypeRepository;
import com.grivetyglobals.invoiceiq.repository.hrms.LeaveSchemeRepository;
import com.grivetyglobals.invoiceiq.repository.hrms.LeaveSchemeRuleRepository;
import com.grivetyglobals.invoiceiq.repository.hrms.LeaveBalanceRepository;
import com.grivetyglobals.invoiceiq.repository.hrms.LeaveApplicationRepository;
import com.grivetyglobals.invoiceiq.repository.hrms.AttendanceRecordRepository;
import com.grivetyglobals.invoiceiq.repository.hrms.RegularizationRequestRepository;
import com.grivetyglobals.invoiceiq.repository.hrms.PermissionRequestRepository;
import com.grivetyglobals.invoiceiq.repository.hrms.AttendanceExceptionRepository;
import com.grivetyglobals.invoiceiq.repository.hrms.AttendanceLogRepository;
import com.grivetyglobals.invoiceiq.repository.hrms.AttendanceDeviceRepository;
import com.grivetyglobals.invoiceiq.repository.hrms.AttendancePeriodRepository;
import com.grivetyglobals.invoiceiq.repository.hrms.ProcessedAttendanceRepository;
import com.grivetyglobals.invoiceiq.repository.hrms.ApprovalHistoryRepository;
import com.grivetyglobals.invoiceiq.repository.hrms.ReviewerAssignmentRepository;
import com.grivetyglobals.invoiceiq.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.TextStyle;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class HrmsAttendanceService {

    private final ShiftRepository shiftRepository;
    private final ShiftRotationPatternRepository shiftRotationPatternRepository;
    private final ShiftRosterRepository shiftRosterRepository;
    private final HolidayListRepository holidayListRepository;
    private final HolidayRepository holidayRepository;
    private final AttendanceSchemeRepository attendanceSchemeRepository;
    private final IpMappingRepository ipMappingRepository;
    private final LockConfigurationRepository lockConfigurationRepository;

    private final LeaveTypeRepository leaveTypeRepository;
    private final LeaveSchemeRepository leaveSchemeRepository;
    private final LeaveSchemeRuleRepository leaveSchemeRuleRepository;
    private final LeaveBalanceRepository leaveBalanceRepository;
    private final LeaveApplicationRepository leaveApplicationRepository;

    private final AttendanceRecordRepository attendanceRecordRepository;
    private final RegularizationRequestRepository regularizationRequestRepository;
    private final PermissionRequestRepository permissionRequestRepository;
    private final AttendanceExceptionRepository attendanceExceptionRepository;
    private final AttendanceLogRepository attendanceLogRepository;
    private final AttendanceDeviceRepository attendanceDeviceRepository;

    private final AttendancePeriodRepository attendancePeriodRepository;
    private final ProcessedAttendanceRepository processedAttendanceRepository;
    private final ApprovalHistoryRepository approvalHistoryRepository;

    private final OrganizationRepository organizationRepository;
    private final EmployeeRepository employeeRepository;
    private final PermissionService permissionService;

    private boolean isOwnScopeOnly(String... permissions) {
        User currentUser = SecurityUtils.getCurrentUser();
        boolean isAdmin = currentUser.getAuthorities().stream()
                .anyMatch(a -> "ROLE_SUPER_ADMIN".equals(a.getAuthority())
                        || "ROLE_ORG_ADMIN".equals(a.getAuthority())
                        || "ROLE_COMPANY_ADMIN".equals(a.getAuthority())
                        || "hrms.attendance.manage".equals(a.getAuthority())
                        || "hrms.leave.approve".equals(a.getAuthority()));
        if (isAdmin) return false;
        for (String perm : permissions) {
            DataScope scope = permissionService.getDataScopeForPermission(currentUser, perm);
            if (scope != null && scope != DataScope.OWN) {
                return false;
            }
        }
        return true;
    }

    private Employee requireOwnEmployee() {
        User currentUser = SecurityUtils.getCurrentUser();
        return employeeRepository.findByUserId(currentUser.getId())
                .orElseThrow(() -> new BusinessValidationException("No employee profile is linked to your account."));
    }

    private UUID resolveScopedEmployeeId(UUID requestedEmployeeId, String... permissions) {
        if (isOwnScopeOnly(permissions)) {
            return requireOwnEmployee().getId();
        }
        return requestedEmployeeId;
    }

    private void assertOwnRecordAccess(Employee recordEmployee, String... permissions) {
        if (isOwnScopeOnly(permissions)) {
            Employee own = requireOwnEmployee();
            if (recordEmployee == null || !own.getId().equals(recordEmployee.getId())) {
                throw new AccessDeniedException("Access Denied: You can only access your own records.");
            }
        }
    }

    private BigDecimal computeLeaveDuration(LocalDate fromDate, LocalDate toDate, String fromSession, String toSession) {
        if (fromDate == null || toDate == null) {
            throw new BusinessValidationException("From Date and To Date are required.");
        }
        if (toDate.isBefore(fromDate)) {
            throw new BusinessValidationException("To Date cannot be earlier than From Date.");
        }
        if (fromDate.equals(toDate)
                && "Session 2".equalsIgnoreCase(fromSession)
                && "Session 1".equalsIgnoreCase(toSession)) {
            throw new BusinessValidationException("For a single-day leave, To Session cannot be earlier than From Session.");
        }
        long inclusiveDays = java.time.temporal.ChronoUnit.DAYS.between(fromDate, toDate) + 1;
        BigDecimal days = BigDecimal.valueOf(inclusiveDays);
        if ("Session 2".equalsIgnoreCase(fromSession)) {
            days = days.subtract(new BigDecimal("0.5"));
        }
        if ("Session 1".equalsIgnoreCase(toSession)) {
            days = days.subtract(new BigDecimal("0.5"));
        }
        if (days.compareTo(new BigDecimal("0.5")) < 0) {
            days = new BigDecimal("0.5");
        }
        return days.setScale(2, RoundingMode.HALF_UP);
    }

    private boolean isUnpaidLeaveType(LeaveType leaveType) {
        if (leaveType == null) return false;
        String cat = leaveType.getCategory() != null ? leaveType.getCategory().trim().toLowerCase(Locale.ROOT) : "";
        String code = leaveType.getCode() != null ? leaveType.getCode().trim().toLowerCase(Locale.ROOT) : "";
        return cat.contains("unpaid") || cat.contains("lop") || cat.contains("loss of pay")
                || "lop".equals(code) || "lwp".equals(code);
    }

    private Employee resolveDefaultApprover(Employee applicant, UUID orgId) {
        if (applicant == null) return null;
        if (applicant.getReportingManager() != null && !applicant.getReportingManager().getId().equals(applicant.getId())) {
            return applicant.getReportingManager();
        }
        if (applicant.getHrManager() != null && !applicant.getHrManager().getId().equals(applicant.getId())) {
            return applicant.getHrManager();
        }
        return employeeRepository.findByOrganizationId(orgId).stream()
                .filter(e -> !e.getId().equals(applicant.getId()))
                .filter(e -> e.getUser() != null && e.getUser().getUserRoles() != null && e.getUser().getUserRoles().stream()
                        .anyMatch(ur -> ur.getRole() != null && (
                                "ROLE_COMPANY_ADMIN".equals(ur.getRole().getRoleName())
                                        || "ROLE_ORG_ADMIN".equals(ur.getRole().getRoleName())
                                        || "ROLE_HR_MANAGER".equals(ur.getRole().getRoleName()))))
                .findFirst()
                .orElse(null);
    }

    private Organization getCurrentOrganization() {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        if (orgId == null) {
            throw new RuntimeException("Organization context is missing");
        }
        return organizationRepository.findById(orgId)
                .orElseThrow(() -> new RuntimeException("Organization not found"));
    }

    private void recordApprovalHistory(UUID refId, String module, String action, String remarks) {
        try {
            ApprovalHistory history = ApprovalHistory.builder()
                    .organization(getCurrentOrganization())
                    .referenceId(refId)
                    .module(module)
                    .action(action)
                    .performedBy(SecurityUtils.getCurrentUsername())
                    .performedOn(LocalDateTime.now())
                    .remarks(remarks)
                    .build();
            approvalHistoryRepository.save(history);
        } catch (Exception e) {
            log.warn("Failed to record approval history for module={} action={} refId={}: {}", module, action, refId, e.getMessage());
        }
    }

    // ─────────────────────────────────────────────────────────
    // SHIFTS
    // ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<Shift> getAllShifts() {
        return shiftRepository.findByOrganizationId(SecurityUtils.getCurrentOrganizationId());
    }

    @Transactional(readOnly = true)
    public Shift getShiftById(UUID id) {
        var shift = shiftRepository.findById(id).orElseThrow(() -> new RuntimeException("Shift not found"));
        if (!shift.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        return shift;
    }

    @Transactional
    public Shift createShift(Shift shift) {
        shift.setOrganization(getCurrentOrganization());
        if (shift.getActive() == null) shift.setActive(true);
        return shiftRepository.save(shift);
    }

    @Transactional
    public Shift updateShift(UUID id, Shift updated) {
        Shift shift = getShiftById(id);
        shift.setShiftName(updated.getShiftName());
        shift.setShiftCode(updated.getShiftCode());
        shift.setDescription(updated.getDescription());
        shift.setStartTime(updated.getStartTime());
        shift.setEndTime(updated.getEndTime());
        shift.setGraceTime(updated.getGraceTime());
        shift.setLateGraceMinutes(updated.getLateGraceMinutes());
        shift.setEarlyExitGraceMinutes(updated.getEarlyExitGraceMinutes());
        shift.setHalfDayHours(updated.getHalfDayHours());
        shift.setFullDayHours(updated.getFullDayHours());
        shift.setBreakStart(updated.getBreakStart());
        shift.setBreakEnd(updated.getBreakEnd());
        shift.setFlexibleShift(updated.getFlexibleShift());
        shift.setOvertimeAllowed(updated.getOvertimeAllowed());
        shift.setNightShift(updated.getNightShift());
        if (updated.getActive() != null) shift.setActive(updated.getActive());
        return shiftRepository.save(shift);
    }

    @Transactional
    public void deleteShift(UUID id) {
        getShiftById(id); // validates ownership
        shiftRepository.deleteById(id);
    }

    // ─────────────────────────────────────────────────────────
    // SHIFT ROTATION PATTERNS
    // ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<ShiftRotationPattern> getShiftRotationPatterns() {
        return shiftRotationPatternRepository.findByOrganizationId(SecurityUtils.getCurrentOrganizationId());
    }

    @Transactional(readOnly = true)
    public ShiftRotationPattern getShiftRotationPatternById(UUID id) {
        var shiftRotationPattern = shiftRotationPatternRepository.findById(id).orElseThrow(() -> new RuntimeException("Rotation pattern not found"));
        if (!shiftRotationPattern.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        return shiftRotationPattern;
    }

    @Transactional
    public ShiftRotationPattern createShiftRotationPattern(ShiftRotationPattern pattern) {
        pattern.setOrganization(getCurrentOrganization());
        return shiftRotationPatternRepository.save(pattern);
    }

    @Transactional
    public ShiftRotationPattern updateShiftRotationPattern(UUID id, ShiftRotationPattern updated) {
        ShiftRotationPattern pattern = getShiftRotationPatternById(id);
        pattern.setPatternName(updated.getPatternName());
        pattern.setRotationDays(updated.getRotationDays());
        pattern.setPatternSequence(updated.getPatternSequence());
        return shiftRotationPatternRepository.save(pattern);
    }

    @Transactional
    public void deleteShiftRotationPattern(UUID id) {
        getShiftRotationPatternById(id); // validates ownership
        shiftRotationPatternRepository.deleteById(id);
    }

    // ─────────────────────────────────────────────────────────
    // SHIFT ROSTERS
    // ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<ShiftRoster> getShiftRosters() {
        return shiftRosterRepository.findByOrganizationId(SecurityUtils.getCurrentOrganizationId());
    }

    @Transactional(readOnly = true)
    public ShiftRoster getShiftRosterById(UUID id) {
        var shiftRoster = shiftRosterRepository.findById(id).orElseThrow(() -> new RuntimeException("Roster not found"));
        if (!shiftRoster.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        return shiftRoster;
    }

    @Transactional
    public ShiftRoster createShiftRoster(ShiftRoster roster) {
        roster.setOrganization(getCurrentOrganization());
        if (roster.getPublished() == null) roster.setPublished(false);
        if (roster.getOverridden() == null) roster.setOverridden(false);
        return shiftRosterRepository.save(roster);
    }

    @Transactional
    public ShiftRoster updateShiftRoster(UUID id, ShiftRoster updated) {
        ShiftRoster roster = getShiftRosterById(id);
        if (updated.getAssignedShift() != null) roster.setAssignedShift(updated.getAssignedShift());
        if (updated.getRosterDate() != null) roster.setRosterDate(updated.getRosterDate());
        if (updated.getOverridden() != null) roster.setOverridden(updated.getOverridden());
        if (updated.getPublished() != null) roster.setPublished(updated.getPublished());
        return shiftRosterRepository.save(roster);
    }

    @Transactional
    public void deleteShiftRoster(UUID id) {
        getShiftRosterById(id); // validates ownership
        shiftRosterRepository.deleteById(id);
    }

    // ─────────────────────────────────────────────────────────
    // HOLIDAY LIST & HOLIDAYS
    // ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<HolidayList> getHolidayLists() {
        return holidayListRepository.findByOrganizationId(SecurityUtils.getCurrentOrganizationId());
    }

    @Transactional(readOnly = true)
    public HolidayList getHolidayListById(UUID id) {
        var holidayList = holidayListRepository.findById(id).orElseThrow(() -> new RuntimeException("Holiday list not found"));
        if (!holidayList.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        return holidayList;
    }

    @Transactional
    public HolidayList createHolidayList(HolidayList list) {
        if (list.getHolidayList() == null || list.getHolidayList().isBlank()) {
            throw new BusinessValidationException("Holiday list name is required.");
        }
        list.setHolidayList(list.getHolidayList().trim());
        if (list.getYear() == null) {
            list.setYear(LocalDate.now().getYear());
        }
        list.setOrganization(getCurrentOrganization());
        return holidayListRepository.save(list);
    }

    @Transactional
    public HolidayList updateHolidayList(UUID id, HolidayList updated) {
        HolidayList list = getHolidayListById(id);
        if (updated.getHolidayList() != null && !updated.getHolidayList().isBlank()) {
            list.setHolidayList(updated.getHolidayList().trim());
        }
        if (updated.getYear() != null) {
            list.setYear(updated.getYear());
        }
        list.setLocationId(updated.getLocationId());
        return holidayListRepository.save(list);
    }

    @Transactional
    public void deleteHolidayList(UUID id) {
        getHolidayListById(id); // validates ownership
        holidayListRepository.deleteById(id);
    }

    @Transactional(readOnly = true)
    public List<Holiday> getHolidaysByListId(UUID listId) {
        getHolidayListById(listId); // enforce org tenancy
        return holidayRepository.findByHolidayListId(listId);
    }

    @Transactional(readOnly = true)
    public List<Holiday> getAllHolidays() {
        return holidayRepository.findByHolidayListOrganizationId(SecurityUtils.getCurrentOrganizationId());
    }

    @Transactional(readOnly = true)
    public Holiday getHolidayById(UUID id) {
        var holiday = holidayRepository.findById(id).orElseThrow(() -> new RuntimeException("Holiday not found"));
        if (holiday.getHolidayList() != null && !holiday.getHolidayList().getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        return holiday;
    }

    @Transactional
    public Holiday createHoliday(UUID listId, Holiday holiday) {
        HolidayList list = getHolidayListById(listId);
        holiday.setHolidayList(list);
        if (holiday.getActive() == null) holiday.setActive(true);
        return holidayRepository.save(holiday);
    }

    @Transactional
    public Holiday createHolidayDirect(Holiday holiday) {
        if (holiday.getHolidayList() != null && holiday.getHolidayList().getId() != null) {
            HolidayList list = getHolidayListById(holiday.getHolidayList().getId());
            holiday.setHolidayList(list);
        }
        if (holiday.getActive() == null) holiday.setActive(true);
        return holidayRepository.save(holiday);
    }


    @Transactional
    public Holiday updateHoliday(UUID id, Holiday updated) {
        Holiday holiday = getHolidayById(id);
        holiday.setHolidayDate(updated.getHolidayDate());
        holiday.setHolidayName(updated.getHolidayName());
        holiday.setHolidayType(updated.getHolidayType());
        holiday.setLocation(updated.getLocation());
        holiday.setOptional(updated.getOptional());
        holiday.setRestrictedHoliday(updated.getRestrictedHoliday());
        holiday.setDescription(updated.getDescription());
        if (updated.getActive() != null) holiday.setActive(updated.getActive());
        return holidayRepository.save(holiday);
    }

    @Transactional
    public void deleteHoliday(UUID id) {
        getHolidayById(id); // validates ownership via parent HolidayList
        holidayRepository.deleteById(id);
    }

    // ─────────────────────────────────────────────────────────
    // ATTENDANCE SCHEMES, IP MAPPINGS, LOCK CONFIG
    // ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<AttendanceScheme> getAttendanceSchemes() {
        return attendanceSchemeRepository.findByOrganizationId(SecurityUtils.getCurrentOrganizationId());
    }

    @Transactional(readOnly = true)
    public AttendanceScheme getAttendanceSchemeById(UUID id) {
        var attendanceScheme = attendanceSchemeRepository.findById(id).orElseThrow(() -> new RuntimeException("Scheme not found"));
        if (!attendanceScheme.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        return attendanceScheme;
    }

    @Transactional
    public AttendanceScheme createAttendanceScheme(AttendanceScheme scheme) {
        scheme.setOrganization(getCurrentOrganization());
        return attendanceSchemeRepository.save(scheme);
    }

    @Transactional
    public AttendanceScheme updateAttendanceScheme(UUID id, AttendanceScheme updated) {
        AttendanceScheme scheme = getAttendanceSchemeById(id);
        scheme.setSchemeName(updated.getSchemeName());
        scheme.setSchemeDescription(updated.getSchemeDescription());
        scheme.setDefaultShift(updated.getDefaultShift());
        scheme.setHolidayList(updated.getHolidayList());
        scheme.setWeekendConfiguration(updated.getWeekendConfiguration());
        scheme.setRequireLiveValidation(updated.getRequireLiveValidation());
        scheme.setLatePolicy(updated.getLatePolicy());
        scheme.setOvertimePolicy(updated.getOvertimePolicy());
        scheme.setMinimumHours(updated.getMinimumHours());
        scheme.setHalfDayHours(updated.getHalfDayHours());
        scheme.setGraceMinutes(updated.getGraceMinutes());
        scheme.setAutoRegularization(updated.getAutoRegularization());
        scheme.setAllowMobileAttendance(updated.getAllowMobileAttendance());
        return attendanceSchemeRepository.save(scheme);
    }

    @Transactional
    public void deleteAttendanceScheme(UUID id) {
        getAttendanceSchemeById(id); // validates ownership
        attendanceSchemeRepository.deleteById(id);
    }

    @Transactional(readOnly = true)
    public List<IpMapping> getIpMappings() {
        return ipMappingRepository.findByOrganizationId(SecurityUtils.getCurrentOrganizationId());
    }

    @Transactional(readOnly = true)
    public IpMapping getIpMappingById(UUID id) {
        var ipMapping = ipMappingRepository.findById(id).orElseThrow(() -> new RuntimeException("IP Mapping not found"));
        if (!ipMapping.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        return ipMapping;
    }

    @Transactional
    public IpMapping createIpMapping(IpMapping mapping) {
        mapping.setOrganization(getCurrentOrganization());
        return ipMappingRepository.save(mapping);
    }

    @Transactional
    public IpMapping updateIpMapping(UUID id, IpMapping updated) {
        IpMapping mapping = getIpMappingById(id);
        mapping.setLocationId(updated.getLocationId());
        mapping.setIpAddress(updated.getIpAddress());
        mapping.setDescription(updated.getDescription());
        return ipMappingRepository.save(mapping);
    }

    @Transactional
    public void deleteIpMapping(UUID id) {
        getIpMappingById(id); // validates ownership
        ipMappingRepository.deleteById(id);
    }

    @Transactional(readOnly = true)
    public List<LockConfiguration> getLockConfigurations() {
        return lockConfigurationRepository.findByOrganizationId(SecurityUtils.getCurrentOrganizationId());
    }

    @Transactional(readOnly = true)
    public LockConfiguration getLockConfigurationById(UUID id) {
        var lockConfiguration = lockConfigurationRepository.findById(id).orElseThrow(() -> new RuntimeException("Lock config not found"));
        if (!lockConfiguration.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        return lockConfiguration;
    }

    @Transactional
    public LockConfiguration createLockConfiguration(LockConfiguration config) {
        config.setOrganization(getCurrentOrganization());
        return lockConfigurationRepository.save(config);
    }

    @Transactional
    public LockConfiguration updateLockConfiguration(UUID id, LockConfiguration updated) {
        LockConfiguration config = getLockConfigurationById(id);
        config.setFeature(updated.getFeature());
        config.setLockDays(updated.getLockDays());
        config.setActive(updated.getActive());
        return lockConfigurationRepository.save(config);
    }

    @Transactional
    public void deleteLockConfiguration(UUID id) {
        getLockConfigurationById(id); // validates ownership
        lockConfigurationRepository.deleteById(id);
    }

    // ─────────────────────────────────────────────────────────
    // LEAVE TYPES & SCHEMES
    // ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<LeaveType> getLeaveTypes() {
        return leaveTypeRepository.findByOrganizationId(SecurityUtils.getCurrentOrganizationId());
    }

    @Transactional(readOnly = true)
    public LeaveType getLeaveTypeById(UUID id) {
        var leaveType = leaveTypeRepository.findById(id).orElseThrow(() -> new RuntimeException("Leave type not found"));
        if (!leaveType.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        return leaveType;
    }

    @Transactional
    public LeaveType createLeaveType(LeaveType type) {
        type.setOrganization(getCurrentOrganization());
        if (type.getActive() == null) type.setActive(true);
        return leaveTypeRepository.save(type);
    }

    @Transactional
    public LeaveType updateLeaveType(UUID id, LeaveType updated) {
        LeaveType type = getLeaveTypeById(id);
        type.setName(updated.getName());
        type.setCode(updated.getCode());
        type.setCategory(updated.getCategory());
        type.setDescription(updated.getDescription());
        if (updated.getActive() != null) type.setActive(updated.getActive());
        type.setColor(updated.getColor());
        type.setIcon(updated.getIcon());
        type.setRequiresApproval(updated.getRequiresApproval());
        type.setRequiresAttachment(updated.getRequiresAttachment());
        type.setMinimumDays(updated.getMinimumDays());
        type.setMaximumDays(updated.getMaximumDays());
        type.setGenderRestriction(updated.getGenderRestriction());
        type.setProbationAllowed(updated.getProbationAllowed());
        type.setNoticePeriodRequired(updated.getNoticePeriodRequired());
        type.setAllowHalfDay(updated.getAllowHalfDay());
        type.setAllowHourlyLeave(updated.getAllowHourlyLeave());
        return leaveTypeRepository.save(type);
    }

    @Transactional
    public void deleteLeaveType(UUID id) {
        getLeaveTypeById(id); // validates ownership
        leaveTypeRepository.deleteById(id);
    }

    @Transactional(readOnly = true)
    public List<LeaveScheme> getLeaveSchemes() {
        return leaveSchemeRepository.findByOrganizationId(SecurityUtils.getCurrentOrganizationId());
    }

    @Transactional(readOnly = true)
    public LeaveScheme getLeaveSchemeById(UUID id) {
        var leaveScheme = leaveSchemeRepository.findById(id).orElseThrow(() -> new RuntimeException("Leave scheme not found"));
        if (!leaveScheme.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        return leaveScheme;
    }

    @Transactional
    public LeaveScheme createLeaveScheme(LeaveScheme scheme) {
        scheme.setOrganization(getCurrentOrganization());
        return leaveSchemeRepository.save(scheme);
    }

    @Transactional
    public LeaveScheme updateLeaveScheme(UUID id, LeaveScheme updated) {
        LeaveScheme scheme = getLeaveSchemeById(id);
        scheme.setSchemeName(updated.getSchemeName());
        scheme.setDefaultScheme(updated.getDefaultScheme());
        scheme.setDescription(updated.getDescription());
        return leaveSchemeRepository.save(scheme);
    }

    @Transactional
    public void deleteLeaveScheme(UUID id) {
        getLeaveSchemeById(id); // validates ownership
        leaveSchemeRepository.deleteById(id);
    }

    // ─────────────────────────────────────────────────────────
    // LEAVE BALANCES & APPLICATIONS
    // ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<LeaveBalance> getLeaveBalances(UUID employeeId) {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        UUID scopedEmpId = resolveScopedEmployeeId(employeeId, "hrms.leave.view", "hrms.attendance.view");
        if (scopedEmpId != null) {
            return leaveBalanceRepository.findByEmployeeOrganizationIdAndEmployeeId(orgId, scopedEmpId);
        }
        return leaveBalanceRepository.findByEmployeeOrganizationId(orgId);
    }

    @Transactional
    public LeaveBalance allocateLeaveBalance(Map<String, Object> body) {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        if (body == null || body.get("employeeId") == null || body.get("leaveTypeId") == null) {
            throw new BusinessValidationException("employeeId and leaveTypeId are required.");
        }
        UUID employeeId = UUID.fromString(body.get("employeeId").toString());
        UUID leaveTypeId = UUID.fromString(body.get("leaveTypeId").toString());
        int year = body.get("year") != null ? Integer.parseInt(body.get("year").toString()) : LocalDate.now().getYear();
        BigDecimal granted = body.get("granted") != null ? new BigDecimal(body.get("granted").toString()) : BigDecimal.ZERO;
        BigDecimal opening = body.get("openingBalance") != null ? new BigDecimal(body.get("openingBalance").toString()) : BigDecimal.ZERO;

        if (granted.compareTo(BigDecimal.ZERO) < 0 || opening.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessValidationException("Leave balance values cannot be negative.");
        }

        Employee employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));
        if (!employee.getOrganization().getId().equals(orgId)) {
            throw new AccessDeniedException("Access Denied: Employee belongs to another organization.");
        }
        LeaveType leaveType = getLeaveTypeById(leaveTypeId);

        LeaveBalance balance = leaveBalanceRepository
                .findByEmployeeIdAndLeaveTypeIdAndYear(employeeId, leaveTypeId, year)
                .orElse(LeaveBalance.builder()
                        .employee(employee)
                        .leaveType(leaveType)
                        .year(year)
                        .availed(BigDecimal.ZERO)
                        .encashed(BigDecimal.ZERO)
                        .lapsed(BigDecimal.ZERO)
                        .build());

        balance.setOpeningBalance(opening);
        balance.setGranted(granted);
        BigDecimal availed = balance.getAvailed() != null ? balance.getAvailed() : BigDecimal.ZERO;
        BigDecimal encashed = balance.getEncashed() != null ? balance.getEncashed() : BigDecimal.ZERO;
        BigDecimal lapsed = balance.getLapsed() != null ? balance.getLapsed() : BigDecimal.ZERO;
        BigDecimal available = opening.add(granted).subtract(availed).subtract(encashed).subtract(lapsed);
        balance.setAvailable(available.max(BigDecimal.ZERO));
        return leaveBalanceRepository.save(balance);
    }

    @Transactional
    public int initializeOrgLeaveBalances(Integer yearParam) {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        int year = yearParam != null ? yearParam : LocalDate.now().getYear();
        List<Employee> employees = employeeRepository.findByOrganizationId(orgId).stream()
                .filter(e -> e.getEmploymentStatus() == null || "ACTIVE".equalsIgnoreCase(e.getEmploymentStatus()))
                .collect(Collectors.toList());
        List<LeaveType> leaveTypes = leaveTypeRepository.findByOrganizationId(orgId).stream()
                .filter(lt -> lt.getActive() == null || lt.getActive())
                .collect(Collectors.toList());

        int created = 0;
        for (Employee emp : employees) {
            for (LeaveType lt : leaveTypes) {
                if (isUnpaidLeaveType(lt)) continue;
                if (leaveBalanceRepository.findByEmployeeIdAndLeaveTypeIdAndYear(emp.getId(), lt.getId(), year).isEmpty()) {
                    BigDecimal defaultDays = defaultAnnualAllocation(lt);
                    leaveBalanceRepository.save(LeaveBalance.builder()
                            .employee(emp)
                            .leaveType(lt)
                            .year(year)
                            .openingBalance(BigDecimal.ZERO)
                            .granted(defaultDays)
                            .availed(BigDecimal.ZERO)
                            .encashed(BigDecimal.ZERO)
                            .lapsed(BigDecimal.ZERO)
                            .available(defaultDays)
                            .build());
                    created++;
                }
            }
        }
        return created;
    }

    private BigDecimal defaultAnnualAllocation(LeaveType lt) {
        String code = lt.getCode() != null ? lt.getCode().trim().toUpperCase(Locale.ROOT) : "";
        return switch (code) {
            case "CL" -> BigDecimal.valueOf(12);
            case "SL" -> BigDecimal.valueOf(10);
            case "EL", "PL" -> BigDecimal.valueOf(15);
            default -> BigDecimal.valueOf(12);
        };
    }

    @Transactional(readOnly = true)
    public List<LeaveApplication> getLeaveApplicationsFiltered(String status, UUID employeeId) {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        UUID scopedEmpId = resolveScopedEmployeeId(employeeId, "hrms.leave.view", "hrms.attendance.view");
        String normalizedStatus = (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status.trim()))
                ? status.trim()
                : null;

        if (normalizedStatus != null && scopedEmpId != null) {
            return leaveApplicationRepository.findByOrganizationIdAndEmployeeIdAndStatusIgnoreCase(orgId, scopedEmpId, normalizedStatus);
        } else if (normalizedStatus != null) {
            return leaveApplicationRepository.findByOrganizationIdAndStatusIgnoreCase(orgId, normalizedStatus);
        } else if (scopedEmpId != null) {
            return leaveApplicationRepository.findByOrganizationIdAndEmployeeId(orgId, scopedEmpId);
        }
        return leaveApplicationRepository.findByOrganizationId(orgId);
    }

    @Transactional(readOnly = true)
    public LeaveApplication getLeaveApplicationById(UUID id) {
        var leaveApplication = leaveApplicationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Leave application not found"));
        if (!leaveApplication.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new AccessDeniedException("Access Denied");
        }
        assertOwnRecordAccess(leaveApplication.getEmployee(), "hrms.leave.view", "hrms.attendance.view");
        return leaveApplication;
    }

    @Transactional
    public LeaveApplication createLeaveApplication(LeaveApplication app) {
        Organization org = getCurrentOrganization();
        UUID orgId = org.getId();

        // Prevent impersonation: OWN-scoped callers always apply for themselves
        Employee applicant;
        if (isOwnScopeOnly("hrms.attendance.manage", "hrms.leave.approve")) {
            applicant = requireOwnEmployee();
        } else if (app.getEmployee() != null && app.getEmployee().getId() != null) {
            applicant = employeeRepository.findById(app.getEmployee().getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));
            if (!applicant.getOrganization().getId().equals(orgId)) {
                throw new AccessDeniedException("Access Denied: Employee belongs to another organization.");
            }
        } else {
            applicant = requireOwnEmployee();
        }
        app.setEmployee(applicant);

        if (app.getLeaveType() == null || app.getLeaveType().getId() == null) {
            throw new BusinessValidationException("Leave type is required.");
        }
        LeaveType leaveType = getLeaveTypeById(app.getLeaveType().getId());
        app.setLeaveType(leaveType);

        // Compute & validate dates and duration
        BigDecimal duration = computeLeaveDuration(app.getFromDate(), app.getToDate(), app.getFromSession(), app.getToSession());
        app.setDuration(duration);

        // Check overlapping active (Pending / Approved) leave applications
        List<LeaveApplication> existing = leaveApplicationRepository.findByOrganizationIdAndEmployeeId(orgId, applicant.getId());
        boolean overlaps = existing.stream()
                .filter(e -> "Pending".equalsIgnoreCase(e.getStatus()) || "Approved".equalsIgnoreCase(e.getStatus()))
                .anyMatch(e -> e.getFromDate() != null && e.getToDate() != null
                        && !app.getToDate().isBefore(e.getFromDate())
                        && !app.getFromDate().isAfter(e.getToDate()));
        if (overlaps) {
            throw new BusinessValidationException("You already have a pending or approved leave overlapping these dates.");
        }

        // Strict Paid leave balance validation
        if (!isUnpaidLeaveType(leaveType)) {
            int year = app.getFromDate().getYear();
            Optional<LeaveBalance> balOpt = leaveBalanceRepository
                    .findByEmployeeIdAndLeaveTypeIdAndYear(applicant.getId(), leaveType.getId(), year);
            BigDecimal available = balOpt.map(b -> b.getAvailable() != null ? b.getAvailable() : BigDecimal.ZERO)
                    .orElse(BigDecimal.ZERO);
            if (available.compareTo(duration) < 0) {
                throw new BusinessValidationException(
                        String.format("Insufficient %s balance (available: %s days, requested: %s days). Please allocate balance or choose Unpaid/LOP leave.",
                                leaveType.getName(), available.stripTrailingZeros().toPlainString(), duration.stripTrailingZeros().toPlainString()));
            }
        }

        // Auto-assign approver if not explicitly provided
        if (app.getApprover() == null) {
            app.setApprover(resolveDefaultApprover(applicant, orgId));
        }

        app.setOrganization(org);
        app.setStatus("Pending");
        if (app.getAppliedOn() == null) app.setAppliedOn(LocalDate.now());
        if (app.getLeaveNumber() == null) {
            app.setLeaveNumber("LV-" + System.currentTimeMillis() % 100000);
        }
        return leaveApplicationRepository.save(app);
    }

    @Transactional
    public LeaveApplication updateLeaveApplication(UUID id, LeaveApplication updated) {
        LeaveApplication app = getLeaveApplicationById(id);
        if (!"Pending".equalsIgnoreCase(app.getStatus()) && isOwnScopeOnly("hrms.attendance.manage", "hrms.leave.approve")) {
            throw new BusinessValidationException("Only pending leave applications can be edited.");
        }
        if (updated.getReason() != null) app.setReason(updated.getReason());
        if (updated.getFromDate() != null) app.setFromDate(updated.getFromDate());
        if (updated.getToDate() != null) app.setToDate(updated.getToDate());
        if (updated.getFromSession() != null) app.setFromSession(updated.getFromSession());
        if (updated.getToSession() != null) app.setToSession(updated.getToSession());
        app.setDuration(computeLeaveDuration(app.getFromDate(), app.getToDate(), app.getFromSession(), app.getToSession()));
        return leaveApplicationRepository.save(app);
    }

    @Transactional
    public void deleteLeaveApplication(UUID id) {
        LeaveApplication app = getLeaveApplicationById(id);
        if (!"Pending".equalsIgnoreCase(app.getStatus()) && isOwnScopeOnly("hrms.attendance.manage", "hrms.leave.approve")) {
            throw new BusinessValidationException("Only pending leave applications can be deleted.");
        }
        leaveApplicationRepository.deleteById(id);
    }

    @Transactional
    public LeaveApplication approveLeaveApplication(UUID id, String remarks) {
        LeaveApplication app = getLeaveApplicationById(id);
        if ("Approved".equalsIgnoreCase(app.getStatus())) {
            throw new BusinessValidationException("This leave application is already approved.");
        }

        BigDecimal duration = app.getDuration() != null
                ? app.getDuration()
                : computeLeaveDuration(app.getFromDate(), app.getToDate(), app.getFromSession(), app.getToSession());
        app.setDuration(duration);

        // Verify & deduct from leave balance for Paid leave types
        int currentYear = app.getFromDate() != null ? app.getFromDate().getYear() : LocalDate.now().getYear();
        if (app.getEmployee() != null && app.getLeaveType() != null && !isUnpaidLeaveType(app.getLeaveType())) {
            LeaveBalance bal = leaveBalanceRepository
                    .findByEmployeeIdAndLeaveTypeIdAndYear(app.getEmployee().getId(), app.getLeaveType().getId(), currentYear)
                    .orElseThrow(() -> new BusinessValidationException(
                            "No leave balance allocated for " + app.getLeaveType().getName() + " in " + currentYear + "."));
            BigDecimal avail = bal.getAvailable() != null ? bal.getAvailable() : BigDecimal.ZERO;
            if (avail.compareTo(duration) < 0) {
                throw new BusinessValidationException(
                        String.format("Insufficient %s balance to approve (available: %s, required: %s).",
                                app.getLeaveType().getName(), avail.stripTrailingZeros().toPlainString(), duration.stripTrailingZeros().toPlainString()));
            }
            BigDecimal availed = bal.getAvailed() != null ? bal.getAvailed() : BigDecimal.ZERO;
            bal.setAvailed(availed.add(duration));
            bal.setAvailable(avail.subtract(duration));
            leaveBalanceRepository.save(bal);
        }

        if (app.getApprover() == null) {
            employeeRepository.findByUserId(SecurityUtils.getCurrentUser().getId()).ifPresent(app::setApprover);
        }
        app.setStatus("Approved");
        app.setApprovalRemarks(remarks);
        app.setApprovedAt(LocalDateTime.now());

        recordApprovalHistory(app.getId(), "Leave", "Approved", remarks);
        return leaveApplicationRepository.save(app);
    }

    @Transactional
    public LeaveApplication rejectLeaveApplication(UUID id, String remarks) {
        LeaveApplication app = getLeaveApplicationById(id);
        if (app.getApprover() == null) {
            employeeRepository.findByUserId(SecurityUtils.getCurrentUser().getId()).ifPresent(app::setApprover);
        }
        app.setStatus("Rejected");
        app.setApprovalRemarks(remarks);
        app.setApprovedAt(LocalDateTime.now());
        recordApprovalHistory(app.getId(), "Leave", "Rejected", remarks);
        return leaveApplicationRepository.save(app);
    }

    @Transactional
    public LeaveApplication cancelLeaveApplication(UUID id, String reason) {
        LeaveApplication app = getLeaveApplicationById(id);
        boolean wasApproved = "Approved".equalsIgnoreCase(app.getStatus());
        app.setStatus("Cancelled");
        app.setCancelReason(reason);

        // Restore balance if an approved leave is cancelled
        if (wasApproved && app.getEmployee() != null && app.getLeaveType() != null && !isUnpaidLeaveType(app.getLeaveType())) {
            int year = app.getFromDate() != null ? app.getFromDate().getYear() : LocalDate.now().getYear();
            BigDecimal duration = app.getDuration() != null ? app.getDuration() : BigDecimal.ONE;
            leaveBalanceRepository.findByEmployeeIdAndLeaveTypeIdAndYear(app.getEmployee().getId(), app.getLeaveType().getId(), year)
                    .ifPresent(bal -> {
                        BigDecimal availed = bal.getAvailed() != null ? bal.getAvailed() : BigDecimal.ZERO;
                        BigDecimal avail = bal.getAvailable() != null ? bal.getAvailable() : BigDecimal.ZERO;
                        bal.setAvailed(availed.subtract(duration).max(BigDecimal.ZERO));
                        bal.setAvailable(avail.add(duration));
                        leaveBalanceRepository.save(bal);
                    });
        }

        recordApprovalHistory(app.getId(), "Leave", "Cancelled", reason);
        return leaveApplicationRepository.save(app);
    }

    // ─────────────────────────────────────────────────────────
    // ATTENDANCE RECORDS, CHECK-IN/OUT
    // ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<AttendanceRecord> getAttendanceRecords() {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        UUID scopedEmpId = resolveScopedEmployeeId(null, "hrms.attendance.view");
        if (scopedEmpId != null) {
            return attendanceRecordRepository.findByOrganizationIdAndEmployeeId(orgId, scopedEmpId);
        }
        return attendanceRecordRepository.findByOrganizationId(orgId);
    }

    @Transactional(readOnly = true)
    public List<AttendanceRecord> getAttendanceRecordsFiltered(String status, UUID employeeId, LocalDate startDate, LocalDate endDate) {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        UUID scopedEmpId = resolveScopedEmployeeId(employeeId, "hrms.attendance.view");
        String normalizedStatus = (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status.trim()))
                ? status.trim()
                : null;

        if (startDate != null && endDate != null) {
            if (normalizedStatus != null && scopedEmpId != null) {
                return attendanceRecordRepository.findByOrganizationIdAndEmployeeIdAndAttendanceDateBetweenAndStatusIgnoreCase(
                        orgId, scopedEmpId, startDate, endDate, normalizedStatus);
            } else if (normalizedStatus != null) {
                return attendanceRecordRepository.findByOrganizationIdAndAttendanceDateBetweenAndStatusIgnoreCase(
                        orgId, startDate, endDate, normalizedStatus);
            } else if (scopedEmpId != null) {
                return attendanceRecordRepository.findByOrganizationIdAndEmployeeIdAndAttendanceDateBetween(
                        orgId, scopedEmpId, startDate, endDate);
            } else {
                return attendanceRecordRepository.findByOrganizationIdAndAttendanceDateBetween(orgId, startDate, endDate);
            }
        }

        if (normalizedStatus != null && scopedEmpId != null) {
            return attendanceRecordRepository.findByOrganizationIdAndEmployeeIdAndStatusIgnoreCase(orgId, scopedEmpId, normalizedStatus);
        } else if (normalizedStatus != null) {
            return attendanceRecordRepository.findByOrganizationIdAndStatusIgnoreCase(orgId, normalizedStatus);
        } else if (scopedEmpId != null) {
            return attendanceRecordRepository.findByOrganizationIdAndEmployeeId(orgId, scopedEmpId);
        }
        return getAttendanceRecords();
    }

    @Transactional(readOnly = true)
    public AttendanceRecord getAttendanceRecordById(UUID id) {
        var attendanceRecord = attendanceRecordRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Attendance record not found"));
        if (!attendanceRecord.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new AccessDeniedException("Access Denied");
        }
        assertOwnRecordAccess(attendanceRecord.getEmployee(), "hrms.attendance.view");
        return attendanceRecord;
    }

    @Transactional
    public AttendanceRecord createOrUpdateRecord(AttendanceRecord rec) {
        rec.setOrganization(getCurrentOrganization());
        return attendanceRecordRepository.save(rec);
    }

    @Transactional
    public AttendanceRecord updateAttendanceRecord(UUID id, AttendanceRecord updated) {
        AttendanceRecord rec = getAttendanceRecordById(id);
        if (updated.getCheckIn() != null) rec.setCheckIn(updated.getCheckIn());
        if (updated.getCheckOut() != null) rec.setCheckOut(updated.getCheckOut());
        if (updated.getStatus() != null) rec.setStatus(updated.getStatus());
        if (updated.getWorkingHours() != null) rec.setWorkingHours(updated.getWorkingHours());
        if (updated.getRemarks() != null) rec.setRemarks(updated.getRemarks());
        return attendanceRecordRepository.save(rec);
    }

    @Transactional
    public void deleteAttendanceRecord(UUID id) {
        getAttendanceRecordById(id); // validates ownership
        attendanceRecordRepository.deleteById(id);
    }

    @Transactional
    public AttendanceRecord checkIn(UUID employeeId, String source, java.math.BigDecimal latitude, java.math.BigDecimal longitude, String locationLabel) {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        UUID targetEmployeeId = resolveScopedEmployeeId(employeeId, "hrms.attendance.manage");
        if (isOwnScopeOnly("hrms.attendance.manage") && !targetEmployeeId.equals(employeeId)) {
            throw new AccessDeniedException("Access Denied: You can only check in for yourself.");
        }
        Employee employee = employeeRepository.findById(targetEmployeeId).orElseThrow(() -> new ResourceNotFoundException("Employee not found"));
        if (!employee.getOrganization().getId().equals(orgId)) {
            throw new AccessDeniedException("Access Denied");
        }
        LocalDate today = LocalDate.now();

        AttendanceRecord record = attendanceRecordRepository.findByOrganizationIdAndEmployeeIdAndAttendanceDate(orgId, employeeId, today)
                .orElse(AttendanceRecord.builder()
                        .organization(getCurrentOrganization())
                        .employee(employee)
                        .attendanceDate(today)
                        .status("Present")
                        .attendanceSource(source != null ? source : "Web")
                        .build());

        if (record.getCheckIn() == null) {
            LocalDateTime now = LocalDateTime.now();
            record.setCheckIn(now);
            record.setCheckInLatitude(latitude);
            record.setCheckInLongitude(longitude);
            record.setCheckInLocation(locationLabel);

            // Compute lateBy against ShiftRoster if assigned
            List<ShiftRoster> rosters = shiftRosterRepository.findByEmployeeIdAndRosterDate(employeeId, today);
            if (!rosters.isEmpty()) {
                Shift shift = rosters.get(0).getAssignedShift();
                if (shift != null && shift.getStartTime() != null) {
                    LocalTime expectedStart = shift.getStartTime();
                    if (shift.getGraceTime() != null) {
                        expectedStart = expectedStart.plusMinutes(shift.getGraceTime());
                    }
                    LocalTime actualTime = now.toLocalTime();
                    if (actualTime.isAfter(expectedStart)) {
                        record.setLateBy((int) java.time.Duration.between(expectedStart, actualTime).toMinutes());
                    } else {
                        record.setLateBy(0);
                    }
                }
            }
        }
        record.setCheckOut(null); // Clear checkout if re-checking in
        record.setCheckOutLatitude(null);
        record.setCheckOutLongitude(null);
        record.setCheckOutLocation(null);
        record.setStatus("Present");
        record = attendanceRecordRepository.save(record);

        AttendanceLog punch = AttendanceLog.builder()
                .organization(getCurrentOrganization())
                .employee(employee)
                .timestamp(LocalDateTime.now())
                .direction("In")
                .source(source != null ? source : "Mobile")
                .latitude(latitude)
                .longitude(longitude)
                .locationLabel(locationLabel)
                .build();
        attendanceLogRepository.save(punch);

        return record;
    }

    @Transactional
    public AttendanceRecord checkOut(UUID employeeId, java.math.BigDecimal latitude, java.math.BigDecimal longitude, String locationLabel) {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        UUID targetEmployeeId = resolveScopedEmployeeId(employeeId, "hrms.attendance.manage");
        if (isOwnScopeOnly("hrms.attendance.manage") && !targetEmployeeId.equals(employeeId)) {
            throw new AccessDeniedException("Access Denied: You can only check out for yourself.");
        }
        Optional<AttendanceLog> lastPunch = attendanceLogRepository
                .findTopByOrganizationIdAndEmployeeIdOrderByTimestampDesc(orgId, targetEmployeeId);
        
        if (lastPunch.isEmpty() || !"In".equals(lastPunch.get().getDirection())) {
            throw new RuntimeException("You must check in before checking out.");
        }
        
        LocalDate shiftDate = lastPunch.get().getTimestamp().toLocalDate();
        AttendanceRecord record = attendanceRecordRepository.findByOrganizationIdAndEmployeeIdAndAttendanceDate(orgId, employeeId, shiftDate)
                .orElseThrow(() -> new RuntimeException("Check-in record not found for the active shift"));

        LocalDateTime now = LocalDateTime.now();
        record.setCheckOut(now);
        record.setCheckOutLatitude(latitude);
        record.setCheckOutLongitude(longitude);
        record.setCheckOutLocation(locationLabel);
        
        AttendanceLog punch = AttendanceLog.builder()
                .organization(getCurrentOrganization())
                .employee(record.getEmployee())
                .timestamp(now)
                .direction("Out")
                .source("Mobile")
                .latitude(latitude)
                .longitude(longitude)
                .locationLabel(locationLabel)
                .build();
        attendanceLogRepository.saveAndFlush(punch);

        // Recalculate total working hours based on all punches for this shift's date up to now
        BigDecimal totalWorkingHours = calculateTotalWorkingHours(orgId, employeeId, shiftDate, now);
        record.setWorkingHours(totalWorkingHours);

        // Compute earlyExit and Half Day against ShiftRoster if assigned
        List<ShiftRoster> rosters = shiftRosterRepository.findByEmployeeIdAndRosterDate(employeeId, shiftDate);
        if (!rosters.isEmpty()) {
            Shift shift = rosters.get(0).getAssignedShift();
            if (shift != null && shift.getEndTime() != null) {
                LocalTime expectedEnd = shift.getEndTime();
                LocalTime actualTime = now.toLocalTime();
                if (actualTime.isBefore(expectedEnd)) {
                    record.setEarlyExit((int) java.time.Duration.between(actualTime, expectedEnd).toMinutes());
                } else {
                    record.setEarlyExit(0);
                }

                if (shift.getHalfDayHours() != null && shift.getFullDayHours() != null) {
                    if (totalWorkingHours.compareTo(shift.getFullDayHours()) < 0 && totalWorkingHours.compareTo(shift.getHalfDayHours()) >= 0) {
                        record.setStatus("Half Day");
                    }
                }
            }
        }

        record = attendanceRecordRepository.save(record);

        return record;
    }

    private BigDecimal calculateTotalWorkingHours(UUID organizationId, UUID employeeId, LocalDate shiftDate, LocalDateTime currentCheckOutTime) {
        LocalDateTime startOfShift = shiftDate.atStartOfDay();
        List<AttendanceLog> logs = attendanceLogRepository
                .findByOrganizationIdAndEmployeeIdAndTimestampBetweenOrderByTimestampAsc(
                        organizationId, employeeId, startOfShift, currentCheckOutTime);
                        
        long totalMinutes = 0;
        LocalDateTime lastInTime = null;
        
        for (AttendanceLog log : logs) {
            if ("In".equals(log.getDirection())) {
                if (lastInTime == null) {
                    lastInTime = log.getTimestamp();
                }
            } else if ("Out".equals(log.getDirection())) {
                if (lastInTime != null) {
                    totalMinutes += java.time.Duration.between(lastInTime, log.getTimestamp()).toMinutes();
                    lastInTime = null; // Reset for next In
                }
            }
        }
        if (lastInTime != null && currentCheckOutTime != null) {
            totalMinutes += java.time.Duration.between(lastInTime, currentCheckOutTime).toMinutes();
        }
        return java.math.BigDecimal.valueOf(totalMinutes).divide(java.math.BigDecimal.valueOf(60), 2, java.math.RoundingMode.HALF_UP);
    }



    @Transactional(readOnly = true)
    public Map<String, Object> getCheckInStatus(UUID employeeId) {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        UUID scopedEmpId = resolveScopedEmployeeId(employeeId, "hrms.attendance.view");
        final UUID effectiveEmployeeId = scopedEmpId != null ? scopedEmpId : employeeId;

        // Determine current state from last punch direction
        Optional<AttendanceLog> lastPunch = attendanceLogRepository
                .findTopByOrganizationIdAndEmployeeIdOrderByTimestampDesc(orgId, effectiveEmployeeId);

        boolean isCurrentlyIn = lastPunch.isPresent() && "In".equals(lastPunch.get().getDirection());

        // Get full day record for the active shift
        LocalDate activeDate = isCurrentlyIn ? lastPunch.get().getTimestamp().toLocalDate() : LocalDate.now();
        Optional<AttendanceRecord> record = attendanceRecordRepository
                .findByOrganizationIdAndEmployeeIdAndAttendanceDate(orgId, effectiveEmployeeId, activeDate);

        Map<String, Object> result = new HashMap<>();
        result.put("currentlyCheckedIn", isCurrentlyIn);
        result.put("lastPunchDirection", lastPunch.map(AttendanceLog::getDirection).orElse(null));
        result.put("lastPunchTime", lastPunch.map(AttendanceLog::getTimestamp).orElse(null));
        record.ifPresent(r -> {
            result.put("firstCheckIn", r.getCheckIn());
            result.put("lastCheckOut", r.getCheckOut());
            if (isCurrentlyIn) {
                result.put("workingHours", calculateTotalWorkingHours(orgId, effectiveEmployeeId, activeDate, LocalDateTime.now()));
            } else {
                result.put("workingHours", r.getWorkingHours());
            }
        });
        return result;
    }

    // ─────────────────────────────────────────────────────────
    // REGULARIZATION & PERMISSION REQUESTS
    // ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<RegularizationRequest> getRegularizationRequests() {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        UUID scopedEmpId = resolveScopedEmployeeId(null, "hrms.attendance.view");
        if (scopedEmpId != null) {
            return regularizationRequestRepository.findByOrganizationIdAndEmployeeId(orgId, scopedEmpId);
        }
        return regularizationRequestRepository.findByOrganizationId(orgId);
    }

    @Transactional(readOnly = true)
    public List<RegularizationRequest> getRegularizationRequestsFiltered(String status) {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        UUID scopedEmpId = resolveScopedEmployeeId(null, "hrms.attendance.view");
        String normalized = (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status.trim())) ? status.trim() : null;
        if (scopedEmpId != null && normalized != null) {
            return regularizationRequestRepository.findByOrganizationIdAndEmployeeIdAndStatusIgnoreCase(orgId, scopedEmpId, normalized);
        } else if (scopedEmpId != null) {
            return regularizationRequestRepository.findByOrganizationIdAndEmployeeId(orgId, scopedEmpId);
        } else if (normalized != null) {
            return regularizationRequestRepository.findByOrganizationIdAndStatusIgnoreCase(orgId, normalized);
        }
        return getRegularizationRequests();
    }

    @Transactional(readOnly = true)
    public RegularizationRequest getRegularizationRequestById(UUID id) {
        var regularizationRequest = regularizationRequestRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Regularization request not found"));
        if (!regularizationRequest.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new AccessDeniedException("Access Denied");
        }
        assertOwnRecordAccess(regularizationRequest.getEmployee(), "hrms.attendance.view");
        return regularizationRequest;
    }

    @Transactional
    public RegularizationRequest createRegularizationRequest(RegularizationRequest req) {
        Organization org = getCurrentOrganization();
        if (isOwnScopeOnly("hrms.attendance.manage", "hrms.leave.approve") || req.getEmployee() == null || req.getEmployee().getId() == null) {
            req.setEmployee(requireOwnEmployee());
        } else {
            Employee emp = employeeRepository.findById(req.getEmployee().getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));
            if (!emp.getOrganization().getId().equals(org.getId())) {
                throw new AccessDeniedException("Access Denied");
            }
            req.setEmployee(emp);
        }
        req.setOrganization(org);
        req.setStatus("Pending");
        if (req.getRequestNumber() == null) {
            req.setRequestNumber("REG-" + System.currentTimeMillis() % 100000);
        }
        return regularizationRequestRepository.save(req);
    }

    @Transactional
    public RegularizationRequest updateRegularizationRequest(UUID id, RegularizationRequest updated) {
        RegularizationRequest req = getRegularizationRequestById(id);
        if (updated.getReason() != null) req.setReason(updated.getReason());
        if (updated.getRequestedCheckIn() != null) req.setRequestedCheckIn(updated.getRequestedCheckIn());
        if (updated.getRequestedCheckOut() != null) req.setRequestedCheckOut(updated.getRequestedCheckOut());
        if (updated.getStatus() != null) req.setStatus(updated.getStatus());
        return regularizationRequestRepository.save(req);
    }

    @Transactional
    public void deleteRegularizationRequest(UUID id) {
        getRegularizationRequestById(id); // validates ownership
        regularizationRequestRepository.deleteById(id);
    }

    @Transactional
    public RegularizationRequest approveRegularizationRequest(UUID id, String remarks) {
        RegularizationRequest req = getRegularizationRequestById(id);
        req.setStatus("Approved");
        req.setApprovalRemarks(remarks);
        req.setApprovedAt(LocalDateTime.now());

        if (req.getEmployee() != null && req.getDate() != null) {
            attendanceRecordRepository.findByEmployeeIdAndAttendanceDate(req.getEmployee().getId(), req.getDate())
                    .ifPresent(rec -> {
                        rec.setRegularized(true);
                        rec.setRegularizationStatus("Approved");
                        attendanceRecordRepository.save(rec);
                    });
        }

        recordApprovalHistory(req.getId(), "Regularization", "Approved", remarks);
        return regularizationRequestRepository.save(req);
    }

    @Transactional
    public RegularizationRequest rejectRegularizationRequest(UUID id, String remarks) {
        RegularizationRequest req = getRegularizationRequestById(id);
        req.setStatus("Rejected");
        req.setApprovalRemarks(remarks);
        req.setApprovedAt(LocalDateTime.now());
        recordApprovalHistory(req.getId(), "Regularization", "Rejected", remarks);
        return regularizationRequestRepository.save(req);
    }

    @Transactional(readOnly = true)
    public List<PermissionRequest> getPermissionRequests() {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        UUID scopedEmpId = resolveScopedEmployeeId(null, "hrms.attendance.view");
        if (scopedEmpId != null) {
            return permissionRequestRepository.findByOrganizationIdAndEmployeeId(orgId, scopedEmpId);
        }
        return permissionRequestRepository.findByOrganizationId(orgId);
    }

    @Transactional(readOnly = true)
    public List<PermissionRequest> getPermissionRequestsFiltered(String status) {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        UUID scopedEmpId = resolveScopedEmployeeId(null, "hrms.attendance.view");
        String normalized = (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status.trim())) ? status.trim() : null;
        if (scopedEmpId != null && normalized != null) {
            return permissionRequestRepository.findByOrganizationIdAndEmployeeIdAndStatusIgnoreCase(orgId, scopedEmpId, normalized);
        } else if (scopedEmpId != null) {
            return permissionRequestRepository.findByOrganizationIdAndEmployeeId(orgId, scopedEmpId);
        } else if (normalized != null) {
            return permissionRequestRepository.findByOrganizationIdAndStatusIgnoreCase(orgId, normalized);
        }
        return getPermissionRequests();
    }

    @Transactional(readOnly = true)
    public PermissionRequest getPermissionRequestById(UUID id) {
        var permissionRequest = permissionRequestRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Permission request not found"));
        if (!permissionRequest.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new AccessDeniedException("Access Denied");
        }
        assertOwnRecordAccess(permissionRequest.getEmployee(), "hrms.attendance.view");
        return permissionRequest;
    }

    @Transactional
    public PermissionRequest createPermissionRequest(PermissionRequest req) {
        Organization org = getCurrentOrganization();
        if (isOwnScopeOnly("hrms.attendance.manage", "hrms.leave.approve") || req.getEmployee() == null || req.getEmployee().getId() == null) {
            req.setEmployee(requireOwnEmployee());
        } else {
            Employee emp = employeeRepository.findById(req.getEmployee().getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));
            if (!emp.getOrganization().getId().equals(org.getId())) {
                throw new AccessDeniedException("Access Denied");
            }
            req.setEmployee(emp);
        }
        if (req.getPermissionDate() == null) {
            throw new BusinessValidationException("Permission date is required.");
        }
        if (req.getStartTime() != null && req.getEndTime() != null) {
            if (!req.getEndTime().isAfter(req.getStartTime())) {
                throw new BusinessValidationException("End time must be after start time.");
            }
            long mins = Duration.between(req.getStartTime(), req.getEndTime()).toMinutes();
            req.setTotalHours(BigDecimal.valueOf(mins).divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP));
        }
        req.setOrganization(org);
        req.setStatus("Pending");
        if (req.getPermissionNumber() == null) {
            req.setPermissionNumber("PERM-" + System.currentTimeMillis() % 100000);
        }
        return permissionRequestRepository.save(req);
    }

    @Transactional
    public PermissionRequest updatePermissionRequest(UUID id, PermissionRequest updated) {
        PermissionRequest req = getPermissionRequestById(id);
        if (updated.getReason() != null) req.setReason(updated.getReason());
        if (updated.getStartTime() != null) req.setStartTime(updated.getStartTime());
        if (updated.getEndTime() != null) req.setEndTime(updated.getEndTime());
        if (updated.getStatus() != null) req.setStatus(updated.getStatus());
        return permissionRequestRepository.save(req);
    }

    @Transactional
    public void deletePermissionRequest(UUID id) {
        getPermissionRequestById(id); // validates ownership
        permissionRequestRepository.deleteById(id);
    }

    @Transactional
    public PermissionRequest approvePermissionRequest(UUID id, String remarks) {
        PermissionRequest req = getPermissionRequestById(id);
        req.setStatus("Approved");
        req.setApprovalRemarks(remarks);
        req.setApprovedAt(LocalDateTime.now());
        recordApprovalHistory(req.getId(), "Permission", "Approved", remarks);
        return permissionRequestRepository.save(req);
    }

    @Transactional
    public PermissionRequest rejectPermissionRequest(UUID id, String remarks) {
        PermissionRequest req = getPermissionRequestById(id);
        req.setStatus("Rejected");
        req.setApprovalRemarks(remarks);
        req.setApprovedAt(LocalDateTime.now());
        recordApprovalHistory(req.getId(), "Permission", "Rejected", remarks);
        return permissionRequestRepository.save(req);
    }

    // ─────────────────────────────────────────────────────────
    // EXCEPTIONS, LOGS, DEVICES
    // ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<AttendanceException> getAttendanceExceptions() {
        return attendanceExceptionRepository.findByOrganizationId(SecurityUtils.getCurrentOrganizationId());
    }

    @Transactional(readOnly = true)
    public List<AttendanceException> getAttendanceExceptionsFiltered(Boolean resolved) {
        if (resolved != null) {
            return attendanceExceptionRepository.findByOrganizationIdAndResolved(SecurityUtils.getCurrentOrganizationId(), resolved);
        }
        return getAttendanceExceptions();
    }

    @Transactional(readOnly = true)
    public AttendanceException getAttendanceExceptionById(UUID id) {
        var attendanceException = attendanceExceptionRepository.findById(id).orElseThrow(() -> new RuntimeException("Exception not found"));
        if (!attendanceException.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        return attendanceException;
    }

    @Transactional
    public AttendanceException createAttendanceException(AttendanceException exc) {
        exc.setOrganization(getCurrentOrganization());
        if (exc.getResolved() == null) exc.setResolved(false);
        return attendanceExceptionRepository.save(exc);
    }

    @Transactional
    public AttendanceException updateAttendanceException(UUID id, AttendanceException updated) {
        AttendanceException exc = getAttendanceExceptionById(id);
        if (updated.getDescription() != null) exc.setDescription(updated.getDescription());
        if (updated.getSeverity() != null) exc.setSeverity(updated.getSeverity());
        if (updated.getResolved() != null) exc.setResolved(updated.getResolved());
        return attendanceExceptionRepository.save(exc);
    }

    @Transactional
    public void deleteAttendanceException(UUID id) {
        getAttendanceExceptionById(id); // validates ownership
        attendanceExceptionRepository.deleteById(id);
    }

    @Transactional
    public AttendanceException resolveAttendanceException(UUID id) {
        AttendanceException exc = getAttendanceExceptionById(id);
        exc.setResolved(true);
        exc.setResolvedAt(LocalDateTime.now());
        return attendanceExceptionRepository.save(exc);
    }

    @Transactional(readOnly = true)
    public List<AttendanceLog> getAttendanceLogs() {
        return attendanceLogRepository.findByOrganizationId(SecurityUtils.getCurrentOrganizationId());
    }
    
    @Transactional(readOnly = true)
    public List<AttendanceLog> getAttendanceLogsForRecord(UUID recordId) {
        var record = attendanceRecordRepository.findById(recordId)
            .orElseThrow(() -> new RuntimeException("Attendance Record not found"));
            
        if (!record.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        
        LocalDateTime startOfDay = record.getAttendanceDate().atStartOfDay();
        LocalDateTime endOfDay = record.getCheckOut() != null ? record.getCheckOut().plusHours(12) : LocalDateTime.now().plusHours(12);
        
        return attendanceLogRepository.findByOrganizationIdAndEmployeeIdAndTimestampBetweenOrderByTimestampAsc(
            record.getOrganization().getId(), record.getEmployee().getId(), startOfDay, endOfDay);
    }

    @Transactional(readOnly = true)
    public AttendanceLog getAttendanceLogById(UUID id) {
        var attendanceLog = attendanceLogRepository.findById(id).orElseThrow(() -> new RuntimeException("Log not found"));
        if (!attendanceLog.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        return attendanceLog;
    }

    @Transactional
    public AttendanceLog ingestAttendanceLog(AttendanceLog log) {
        log.setOrganization(getCurrentOrganization());
        if (log.getTimestamp() == null) log.setTimestamp(LocalDateTime.now());
        return attendanceLogRepository.save(log);
    }

    @Transactional
    public AttendanceLog updateAttendanceLog(UUID id, AttendanceLog updated) {
        AttendanceLog log = getAttendanceLogById(id);
        if (updated.getDirection() != null) log.setDirection(updated.getDirection());
        if (updated.getDevice() != null) log.setDevice(updated.getDevice());
        return attendanceLogRepository.save(log);
    }

    @Transactional
    public void deleteAttendanceLog(UUID id) {
        getAttendanceLogById(id); // validates ownership
        attendanceLogRepository.deleteById(id);
    }

    @Transactional(readOnly = true)
    public List<AttendanceDevice> getAttendanceDevices() {
        return attendanceDeviceRepository.findByOrganizationId(SecurityUtils.getCurrentOrganizationId());
    }

    @Transactional(readOnly = true)
    public AttendanceDevice getAttendanceDeviceById(UUID id) {
        var attendanceDevice = attendanceDeviceRepository.findById(id).orElseThrow(() -> new RuntimeException("Device not found"));
        if (!attendanceDevice.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        return attendanceDevice;
    }

    @Transactional
    public AttendanceDevice createAttendanceDevice(AttendanceDevice device) {
        device.setOrganization(getCurrentOrganization());
        if (device.getStatus() == null) device.setStatus("Active");
        return attendanceDeviceRepository.save(device);
    }

    @Transactional
    public AttendanceDevice updateAttendanceDevice(UUID id, AttendanceDevice updated) {
        AttendanceDevice device = getAttendanceDeviceById(id);
        device.setDeviceName(updated.getDeviceName());
        device.setDeviceType(updated.getDeviceType());
        device.setLocation(updated.getLocation());
        device.setIpAddress(updated.getIpAddress());
        if (updated.getStatus() != null) device.setStatus(updated.getStatus());
        return attendanceDeviceRepository.save(device);
    }

    @Transactional
    public void deleteAttendanceDevice(UUID id) {
        getAttendanceDeviceById(id); // validates ownership
        attendanceDeviceRepository.deleteById(id);
    }

    // ─────────────────────────────────────────────────────────
    // PROCESSING & PERIODS
    // ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<AttendancePeriod> getAttendancePeriods() {
        return attendancePeriodRepository.findByOrganizationId(SecurityUtils.getCurrentOrganizationId());
    }

    @Transactional(readOnly = true)
    public AttendancePeriod getAttendancePeriodById(UUID id) {
        var attendancePeriod = attendancePeriodRepository.findById(id).orElseThrow(() -> new RuntimeException("Period not found"));
        if (!attendancePeriod.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        return attendancePeriod;
    }

    @Transactional
    public AttendancePeriod createAttendancePeriod(AttendancePeriod period) {
        period.setOrganization(getCurrentOrganization());
        if (period.getStatus() == null) period.setStatus("Open");
        if (period.getProcessingStatus() == null) period.setProcessingStatus("Open");
        return attendancePeriodRepository.save(period);
    }

    @Transactional
    public AttendancePeriod updateAttendancePeriod(UUID id, AttendancePeriod updated) {
        AttendancePeriod period = getAttendancePeriodById(id);
        if (updated.getPeriodName() != null) period.setPeriodName(updated.getPeriodName());
        if (updated.getStatus() != null) period.setStatus(updated.getStatus());
        if (updated.getProcessingStatus() != null) period.setProcessingStatus(updated.getProcessingStatus());
        return attendancePeriodRepository.save(period);
    }

    @Transactional
    public void deleteAttendancePeriod(UUID id) {
        getAttendancePeriodById(id); // validates ownership
        attendancePeriodRepository.deleteById(id);
    }

    @Transactional
    public AttendancePeriod lockAttendancePeriod(UUID id) {
        AttendancePeriod period = getAttendancePeriodById(id);
        period.setStatus("Locked");
        period.setProcessingStatus("Locked");
        period.setLockedAt(LocalDateTime.now());
        return attendancePeriodRepository.save(period);
    }

    @Transactional
    public AttendancePeriod processAttendancePeriod(UUID id) {
        AttendancePeriod period = getAttendancePeriodById(id);
        period.setProcessingStatus("Processed");
        period.setStatus("Processed");
        period.setProcessedOn(LocalDateTime.now());
        return attendancePeriodRepository.save(period);
    }

    @Transactional(readOnly = true)
    public List<ProcessedAttendance> getProcessedAttendanceByPeriodId(UUID periodId) {
        getAttendancePeriodById(periodId); // enforce org tenancy
        return processedAttendanceRepository.findByPeriodId(periodId);
    }

    @Transactional(readOnly = true)
    public ProcessedAttendance getProcessedAttendanceById(UUID id) {
        var processedAttendance = processedAttendanceRepository.findById(id).orElseThrow(() -> new RuntimeException("Processed attendance not found"));
        if (processedAttendance.getPeriod() != null && !processedAttendance.getPeriod().getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        return processedAttendance;
    }

    @Transactional
    public ProcessedAttendance createProcessedAttendance(ProcessedAttendance pa) {
        return processedAttendanceRepository.save(pa);
    }

    @Transactional
    public ProcessedAttendance updateProcessedAttendance(UUID id, ProcessedAttendance updated) {
        ProcessedAttendance pa = getProcessedAttendanceById(id);
        if (updated.getStatus() != null) pa.setStatus(updated.getStatus());
        if (updated.getPayableDays() != null) pa.setPayableDays(updated.getPayableDays());
        return processedAttendanceRepository.save(pa);
    }

    @Transactional
    public void deleteProcessedAttendance(UUID id) {
        getProcessedAttendanceById(id); // validates ownership via parent period
        processedAttendanceRepository.deleteById(id);
    }

    // ─────────────────────────────────────────────────────────
    // APPROVAL HISTORIES
    // ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<ApprovalHistory> getApprovalHistories() {
        return approvalHistoryRepository.findByOrganizationId(SecurityUtils.getCurrentOrganizationId());
    }

    @Transactional(readOnly = true)
    public ApprovalHistory getApprovalHistoryById(UUID id) {
        var approvalHistory = approvalHistoryRepository.findById(id).orElseThrow(() -> new RuntimeException("Approval history not found"));
        if (!approvalHistory.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        return approvalHistory;
    }

    @Transactional
    public ApprovalHistory createApprovalHistory(ApprovalHistory history) {
        history.setOrganization(getCurrentOrganization());
        if (history.getPerformedOn() == null) history.setPerformedOn(LocalDateTime.now());
        return approvalHistoryRepository.save(history);
    }

    @Transactional
    public ApprovalHistory updateApprovalHistory(UUID id, ApprovalHistory updated) {
        ApprovalHistory h = getApprovalHistoryById(id);
        if (updated.getRemarks() != null) h.setRemarks(updated.getRemarks());
        if (updated.getAction() != null) h.setAction(updated.getAction());
        return approvalHistoryRepository.save(h);
    }

    @Transactional
    public void deleteApprovalHistory(UUID id) {
        getApprovalHistoryById(id); // validates ownership
        approvalHistoryRepository.deleteById(id);
    }

    // ─────────────────────────────────────────────────────────
    // EMPLOYEE ATTENDANCE SUMMARIES
    // ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getEmployeeAttendanceSummaries(UUID employeeId) {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        if (orgId == null) return new ArrayList<>();
        UUID scopedEmpId = resolveScopedEmployeeId(employeeId, "hrms.attendance.view");
        List<AttendanceRecord> records = scopedEmpId != null ?
                attendanceRecordRepository.findByOrganizationIdAndEmployeeId(orgId, scopedEmpId) :
                attendanceRecordRepository.findByOrganizationId(orgId);

        Map<UUID, List<AttendanceRecord>> grouped = records.stream()
                .filter(r -> r.getEmployee() != null)
                .collect(Collectors.groupingBy(r -> r.getEmployee().getId()));

        List<Map<String, Object>> summaries = new ArrayList<>();
        grouped.forEach((empId, empRecords) -> {
            long present = empRecords.stream().filter(r -> "Present".equalsIgnoreCase(r.getStatus())).count();
            long absent = empRecords.stream().filter(r -> "Absent".equalsIgnoreCase(r.getStatus())).count();
            long leave = empRecords.stream().filter(r -> "Leave".equalsIgnoreCase(r.getStatus())).count();
            long late = empRecords.stream().filter(r -> r.getLateBy() != null && r.getLateBy() > 0).count();
            long halfDay = empRecords.stream().filter(r -> "Half Day".equalsIgnoreCase(r.getStatus())).count();
            double overtime = empRecords.stream()
                    .filter(r -> r.getOvertimeHours() != null)
                    .mapToDouble(r -> r.getOvertimeHours().doubleValue()).sum();

            Map<String, Object> summary = new HashMap<>();
            summary.put("id", empId.toString());
            summary.put("employeeId", empId.toString());
            summary.put("present", present);
            summary.put("absent", absent);
            summary.put("leave", leave);
            summary.put("late", late);
            summary.put("halfDay", halfDay);
            summary.put("overtime", overtime);
            summary.put("payableDays", present + leave + (halfDay * 0.5));
            summaries.add(summary);
        });

        return summaries;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getEmployeeAttendanceSummaryById(UUID id) {
        List<Map<String, Object>> summaries = getEmployeeAttendanceSummaries(id);
        if (!summaries.isEmpty()) return summaries.get(0);

        Map<String, Object> empty = new HashMap<>();
        empty.put("id", id.toString());
        empty.put("employeeId", id.toString());
        empty.put("present", 0);
        empty.put("absent", 0);
        empty.put("leave", 0);
        empty.put("late", 0);
        empty.put("halfDay", 0);
        empty.put("overtime", 0);
        empty.put("payableDays", 0);
        return empty;
    }

    // ─────────────────────────────────────────────────────────
    // DASHBOARD
    // ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public Map<String, Object> getAttendanceDashboardKPIs() {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        if (orgId == null) {
            Map<String, Object> emptyKpis = new HashMap<>();
            emptyKpis.put("present", 0);
            emptyKpis.put("absent", 0);
            emptyKpis.put("late", 0);
            emptyKpis.put("lateArrivals", 0);
            emptyKpis.put("onLeave", 0);
            emptyKpis.put("pendingRequests", 0);
            emptyKpis.put("pendingLeaveRequests", 0);
            emptyKpis.put("regularization", 0);
            emptyKpis.put("regularizationRequests", 0);
            emptyKpis.put("trendData", new ArrayList<>());
            emptyKpis.put("leaveData", new ArrayList<>());
            return emptyKpis;
        }
        LocalDate today = LocalDate.now();
        UUID scopedEmpId = resolveScopedEmployeeId(null, "hrms.attendance.view", "hrms.leave.view");

        List<AttendanceRecord> todaysRecords = scopedEmpId != null
                ? attendanceRecordRepository.findByOrganizationIdAndEmployeeIdAndAttendanceDateBetween(orgId, scopedEmpId, today, today)
                : attendanceRecordRepository.findByOrganizationIdAndAttendanceDateBetween(orgId, today, today);
        long present = todaysRecords.stream().filter(r -> "Present".equalsIgnoreCase(r.getStatus())).count();
        long absent = todaysRecords.stream().filter(r -> "Absent".equalsIgnoreCase(r.getStatus())).count();
        long late = todaysRecords.stream().filter(r -> "Late".equalsIgnoreCase(r.getStatus()) || (r.getLateBy() != null && r.getLateBy() > 0)).count();

        List<LeaveApplication> leaves = scopedEmpId != null
                ? leaveApplicationRepository.findByOrganizationIdAndEmployeeId(orgId, scopedEmpId)
                : leaveApplicationRepository.findByOrganizationId(orgId);
        // Count only approved leaves active TODAY (not all historical approved leaves)
        long onLeave = leaves.stream()
                .filter(l -> "Approved".equalsIgnoreCase(l.getStatus())
                        && l.getFromDate() != null && l.getToDate() != null
                        && !today.isBefore(l.getFromDate()) && !today.isAfter(l.getToDate()))
                .count();
        long pendingRequests = leaves.stream().filter(l -> "Pending".equalsIgnoreCase(l.getStatus())).count();

        List<RegularizationRequest> regReqs = scopedEmpId != null
                ? regularizationRequestRepository.findByOrganizationIdAndEmployeeId(orgId, scopedEmpId)
                : regularizationRequestRepository.findByOrganizationId(orgId);
        long regularization = regReqs.stream().filter(r -> "Pending".equalsIgnoreCase(r.getStatus())).count();

        Map<String, Object> kpis = new HashMap<>();
        kpis.put("present", present);
        kpis.put("absent", absent);
        kpis.put("late", late);
        kpis.put("lateArrivals", late);
        kpis.put("onLeave", onLeave);
        kpis.put("pendingRequests", pendingRequests);
        kpis.put("pendingLeaveRequests", pendingRequests);
        kpis.put("regularization", regularization);
        kpis.put("regularizationRequests", regularization);

        // Calculate missing swipes (last 7 days where checkIn is present but checkOut is missing)
        LocalDate sevenDaysAgo = today.minusDays(7);
        List<AttendanceRecord> recentRecords = attendanceRecordRepository.findByOrganizationIdAndAttendanceDateBetween(orgId, sevenDaysAgo, today.minusDays(1));
        long missingSwipes = recentRecords.stream()
                .filter(r -> r.getCheckIn() != null && r.getCheckOut() == null)
                .count();
        kpis.put("missingSwipes", missingSwipes);

        // Calculate upcoming holidays
        List<Holiday> holidays = holidayRepository.findByHolidayListOrganizationId(orgId);
        List<Map<String, Object>> upcomingHolidays = holidays.stream()
                .filter(h -> h.getHolidayDate() != null && !h.getHolidayDate().isBefore(today))
                .sorted(Comparator.comparing(Holiday::getHolidayDate))
                .limit(2)
                .map(h -> {
                    Map<String, Object> map = new HashMap<>();
                    map.put("name", h.getHolidayName());
                    map.put("date", h.getHolidayDate().format(DateTimeFormatter.ofPattern("MMM dd")));
                    return map;
                })
                .collect(Collectors.toList());
        kpis.put("upcomingHolidays", upcomingHolidays);

        // Calculate real 7-day trend data
        List<Map<String, Object>> trendData = new ArrayList<>();
        LocalDate startOfWeek = today.minusDays(6);
        for (int i = 0; i < 7; i++) {
            LocalDate date = startOfWeek.plusDays(i);
            List<AttendanceRecord> dayRecs = attendanceRecordRepository.findByOrganizationIdAndAttendanceDateBetween(orgId, date, date);
            long dayPresent = dayRecs.stream().filter(r -> "Present".equalsIgnoreCase(r.getStatus())).count();
            long dayAbsent = dayRecs.stream().filter(r -> "Absent".equalsIgnoreCase(r.getStatus())).count();

            Map<String, Object> t = new HashMap<>();
            t.put("name", date.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.ENGLISH));
            t.put("Present", dayPresent);
            t.put("Absent", dayAbsent);
            trendData.add(t);
        }
        kpis.put("trendData", trendData);

        // Leave category breakdown from real applications
        Map<String, Long> leaveCounts = leaves.stream()
                .filter(l -> l.getLeaveType() != null && l.getLeaveType().getName() != null)
                .collect(Collectors.groupingBy(l -> l.getLeaveType().getName(), Collectors.counting()));

        List<Map<String, Object>> leaveData = new ArrayList<>();
        if (leaveCounts.isEmpty()) {
            Map<String, Object> c = new HashMap<>(); c.put("name", "Casual"); c.put("value", 0);
            Map<String, Object> s = new HashMap<>(); s.put("name", "Sick"); s.put("value", 0);
            leaveData.add(c); leaveData.add(s);
        } else {
            leaveCounts.forEach((typeName, count) -> {
                Map<String, Object> item = new HashMap<>();
                item.put("name", typeName);
                item.put("value", count);
                leaveData.add(item);
            });
        }
        kpis.put("leaveData", leaveData);

        return kpis;
    }
}
