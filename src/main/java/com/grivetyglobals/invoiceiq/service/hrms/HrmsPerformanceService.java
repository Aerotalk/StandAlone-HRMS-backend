package com.grivetyglobals.invoiceiq.service.hrms;

import com.grivetyglobals.invoiceiq.dto.hrms.performance.*;
import com.grivetyglobals.invoiceiq.entity.Employee;
import com.grivetyglobals.invoiceiq.entity.Organization;
import com.grivetyglobals.invoiceiq.entity.User;
import com.grivetyglobals.invoiceiq.entity.hrms.performance.*;
import com.grivetyglobals.invoiceiq.enums.DataScope;
import com.grivetyglobals.invoiceiq.exception.BusinessValidationException;
import com.grivetyglobals.invoiceiq.exception.ResourceNotFoundException;
import com.grivetyglobals.invoiceiq.repository.EmployeeRepository;
import com.grivetyglobals.invoiceiq.repository.OrganizationRepository;
import com.grivetyglobals.invoiceiq.repository.hrms.performance.*;
import com.grivetyglobals.invoiceiq.security.SecurityUtils;
import com.grivetyglobals.invoiceiq.service.PermissionService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class HrmsPerformanceService {

    private final RatingScaleRepository ratingScaleRepository;
    private final CompetencyRepository competencyRepository;
    private final AppraisalCycleRepository cycleRepository;
    private final PerformanceGoalRepository goalRepository;
    private final SelfReviewRepository selfReviewRepository;
    private final ManagerReviewRepository managerReviewRepository;
    private final CalibrationRecordRepository calibrationRecordRepository;

    private final OrganizationRepository organizationRepository;
    private final EmployeeRepository employeeRepository;
    private final PermissionService permissionService;

    private boolean isOwnScopeOnly() {
        User currentUser = SecurityUtils.getCurrentUser();
        boolean isManagerOrAdmin = currentUser.getAuthorities().stream()
                .anyMatch(a -> "ROLE_SUPER_ADMIN".equals(a.getAuthority())
                        || "ROLE_ORG_ADMIN".equals(a.getAuthority())
                        || "ROLE_COMPANY_ADMIN".equals(a.getAuthority())
                        || "hrms.performance.manage".equals(a.getAuthority()));
        if (isManagerOrAdmin) return false;
        DataScope scope = permissionService.getDataScopeForPermission(currentUser, "hrms.performance.view");
        return scope == null || scope == DataScope.OWN;
    }

    private Employee requireOwnEmployee() {
        User currentUser = SecurityUtils.getCurrentUser();
        return employeeRepository.findByUserId(currentUser.getId())
                .orElseThrow(() -> new BusinessValidationException("No employee profile is linked to your account."));
    }

    private int computeEligibleCount(UUID orgId, List<String> targetDepartments) {
        List<Employee> activeEmployees = employeeRepository.searchAndFilterEmployees(orgId, null, null, "ACTIVE", null, null);
        if (targetDepartments == null || targetDepartments.isEmpty()
                || targetDepartments.stream().anyMatch(d -> "All Departments".equalsIgnoreCase(d) || "ALL".equalsIgnoreCase(d))) {
            return activeEmployees.size();
        }
        Set<String> normalized = targetDepartments.stream()
                .filter(Objects::nonNull)
                .map(s -> s.trim().toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());
        return (int) activeEmployees.stream()
                .filter(e -> e.getDepartment() != null && (
                        normalized.contains(e.getDepartment().getId().toString().toLowerCase(Locale.ROOT))
                                || (e.getDepartment().getDepartmentName() != null
                                    && normalized.contains(e.getDepartment().getDepartmentName().trim().toLowerCase(Locale.ROOT)))))
                .count();
    }

    private Organization getCurrentOrganization() {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        if (orgId == null) {
            throw new RuntimeException("Organization context is missing");
        }
        return organizationRepository.findById(orgId)
                .orElseThrow(() -> new RuntimeException("Organization not found"));
    }

    // ─────────────────────────────────────────────────────────
    // RATING SCALES & COMPETENCIES
    // ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<RatingScaleDTO> getRatingScales() {
        return ratingScaleRepository.findByOrganizationId(SecurityUtils.getCurrentOrganizationId())
                .stream().map(RatingScaleDTO::fromEntity).collect(Collectors.toList());
    }

    @Transactional
    public RatingScaleDTO createRatingScale(RatingScale ratingScale) {
        ratingScale.setOrganization(getCurrentOrganization());
        if (ratingScale.getLevels() != null) {
            ratingScale.getLevels().forEach(lvl -> lvl.setRatingScale(ratingScale));
        }
        return RatingScaleDTO.fromEntity(ratingScaleRepository.save(ratingScale));
    }

    @Transactional(readOnly = true)
    public List<CompetencyDTO> getCompetencies() {
        return competencyRepository.findByOrganizationIdAndActiveTrue(SecurityUtils.getCurrentOrganizationId())
                .stream().map(CompetencyDTO::fromEntity).collect(Collectors.toList());
    }

    @Transactional
    public CompetencyDTO createCompetency(Competency competency) {
        competency.setOrganization(getCurrentOrganization());
        if (competency.getActive() == null) competency.setActive(true);
        return CompetencyDTO.fromEntity(competencyRepository.save(competency));
    }

    @Transactional
    public CompetencyDTO updateCompetency(UUID id, Competency updated) {
        Competency comp = competencyRepository.findById(id).orElseThrow(() -> new RuntimeException("Competency not found"));
        if (!comp.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        comp.setName(updated.getName());
        comp.setDescription(updated.getDescription());
        comp.setCategory(updated.getCategory());
        comp.setWeightage(updated.getWeightage());
        return CompetencyDTO.fromEntity(competencyRepository.save(comp));
    }

    @Transactional
    public void deleteCompetency(UUID id) {
        Competency comp = competencyRepository.findById(id).orElseThrow(() -> new RuntimeException("Competency not found"));
        if (!comp.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        comp.setActive(false);
        competencyRepository.save(comp);
    }

    // ─────────────────────────────────────────────────────────
    // APPRAISAL CYCLES
    // ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<AppraisalCycleDTO> getCycles() {
        return cycleRepository.findByOrganizationIdOrderByCreatedAtDesc(SecurityUtils.getCurrentOrganizationId())
                .stream().map(AppraisalCycleDTO::fromEntity).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public AppraisalCycleDTO getCycleById(UUID id) {
        AppraisalCycle cycle = cycleRepository.findById(id).orElseThrow(() -> new RuntimeException("Cycle not found"));
        if (!cycle.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        return AppraisalCycleDTO.fromEntity(cycle);
    }

    @Transactional
    public AppraisalCycleDTO createCycle(CreateCycleRequest req) {
        if (req.getStartDate() == null || req.getEndDate() == null) {
            throw new BusinessValidationException("Cycle start date and end date are required.");
        }
        if (req.getStartDate().isAfter(req.getEndDate())) {
            throw new BusinessValidationException("Start date cannot be after end date.");
        }

        Organization org = getCurrentOrganization();
        int eligibleCount = computeEligibleCount(org.getId(), req.getTargetDepartments());

        AppraisalCycle cycle = AppraisalCycle.builder()
                .organization(org)
                .name(req.getName().trim())
                .type(req.getType())
                .period(req.getPeriod())
                .startDate(req.getStartDate())
                .endDate(req.getEndDate())
                .selfReviewDeadline(req.getSelfReviewDeadline())
                .managerReviewDeadline(req.getManagerReviewDeadline())
                .hrReviewDeadline(req.getHrReviewDeadline())
                .status(req.getStatus() != null ? req.getStatus() : "Draft")
                .description(req.getDescription())
                .eligibleCount(eligibleCount)
                .completionPercentage(0)
                .build();
                
        return AppraisalCycleDTO.fromEntity(cycleRepository.save(cycle));
    }

    @Transactional
    public AppraisalCycleDTO updateCycle(UUID id, CreateCycleRequest updated) {
        AppraisalCycle cycle = cycleRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Cycle not found"));
        if (!cycle.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new AccessDeniedException("Access Denied");
        }
        if (updated.getStartDate() != null && updated.getEndDate() != null && updated.getStartDate().isAfter(updated.getEndDate())) {
            throw new BusinessValidationException("Start date cannot be after end date.");
        }
        cycle.setName(updated.getName());
        cycle.setType(updated.getType());
        cycle.setPeriod(updated.getPeriod());
        cycle.setStartDate(updated.getStartDate());
        cycle.setEndDate(updated.getEndDate());
        cycle.setSelfReviewDeadline(updated.getSelfReviewDeadline());
        cycle.setManagerReviewDeadline(updated.getManagerReviewDeadline());
        cycle.setHrReviewDeadline(updated.getHrReviewDeadline());
        if (updated.getStatus() != null) cycle.setStatus(updated.getStatus());
        if (updated.getDescription() != null) cycle.setDescription(updated.getDescription());
        if (cycle.getEligibleCount() == null || cycle.getEligibleCount() == 0 || updated.getTargetDepartments() != null) {
            cycle.setEligibleCount(computeEligibleCount(cycle.getOrganization().getId(), updated.getTargetDepartments()));
        }
        return AppraisalCycleDTO.fromEntity(cycleRepository.save(cycle));
    }

    @Transactional
    public void deleteCycle(UUID id) {
        AppraisalCycle cycle = cycleRepository.findById(id).orElseThrow(() -> new RuntimeException("Cycle not found"));
        if (!cycle.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new SecurityException("Access Denied");
        }
        cycleRepository.delete(cycle);
    }

    // ─────────────────────────────────────────────────────────
    // GOALS / KRAs
    // ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<PerformanceGoalDTO> getGoals() {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        List<PerformanceGoal> goals = goalRepository.findByOrganizationId(orgId).stream()
                .filter(g -> !"Cancelled".equalsIgnoreCase(g.getStatus()))
                .collect(Collectors.toList());
        if (isOwnScopeOnly()) {
            Employee own = requireOwnEmployee();
            goals = goals.stream()
                    .filter(g -> g.getEmployee() != null && own.getId().equals(g.getEmployee().getId()))
                    .collect(Collectors.toList());
        }
        return goals.stream().map(PerformanceGoalDTO::fromEntity).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public PerformanceGoalDTO getGoalById(UUID id) {
        PerformanceGoal goal = goalRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Goal not found"));
        if (!goal.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new AccessDeniedException("Access Denied");
        }
        if (isOwnScopeOnly()) {
            Employee own = requireOwnEmployee();
            if (goal.getEmployee() == null || !own.getId().equals(goal.getEmployee().getId())) {
                throw new AccessDeniedException("Access Denied: You can only view your own goals.");
            }
        }
        return PerformanceGoalDTO.fromEntity(goal);
    }

    private void validateGoalWeightage(UUID orgId, UUID employeeId, UUID cycleId, Integer weightage, UUID excludeGoalId) {
        if (weightage == null) return;
        if (weightage < 0 || weightage > 100) {
            throw new BusinessValidationException("Weightage must be between 0% and 100%.");
        }
        if (employeeId != null && cycleId != null) {
            int existingSum = goalRepository.findByOrganizationIdAndCycleId(orgId, cycleId).stream()
                    .filter(g -> !"Cancelled".equalsIgnoreCase(g.getStatus()))
                    .filter(g -> excludeGoalId == null || !g.getId().equals(excludeGoalId))
                    .filter(g -> g.getEmployee() != null && employeeId.equals(g.getEmployee().getId()))
                    .mapToInt(g -> g.getWeightage() != null ? g.getWeightage() : 0)
                    .sum();
            if (existingSum + weightage > 100) {
                throw new BusinessValidationException(
                        "Total goal weightage for this employee in this cycle cannot exceed 100% (existing: "
                                + existingSum + "%, requested: " + weightage + "%).");
            }
        }
    }

    @Transactional
    public PerformanceGoalDTO createGoal(CreateGoalRequest req) {
        Organization org = getCurrentOrganization();
        UUID orgId = org.getId();

        Employee employee = employeeRepository.findById(req.getEmployeeId())
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));
        if (!employee.getOrganization().getId().equals(orgId)) {
            throw new AccessDeniedException("Access Denied: Employee belongs to another organization.");
        }

        AppraisalCycle cycle = cycleRepository.findById(req.getCycleId())
                .orElseThrow(() -> new ResourceNotFoundException("Appraisal cycle not found"));
        if (!cycle.getOrganization().getId().equals(orgId)) {
            throw new AccessDeniedException("Access Denied: Appraisal cycle belongs to another organization.");
        }

        validateGoalWeightage(orgId, employee.getId(), cycle.getId(), req.getWeightage(), null);

        PerformanceGoal goal = PerformanceGoal.builder()
                .organization(org)
                .title(req.getTitle().trim())
                .description(req.getDescription())
                .employee(employee)
                .cycle(cycle)
                .category(req.getCategory() != null && !req.getCategory().isBlank() ? req.getCategory() : "Strategic")
                .weightage(req.getWeightage() != null ? req.getWeightage() : 0)
                .kpi(req.getKpi())
                .targetValue(req.getTargetValue())
                .currentValue(req.getCurrentValue())
                .unit(req.getUnit())
                .dueDate(req.getDueDate())
                .priority(req.getPriority() != null && !req.getPriority().isBlank() ? req.getPriority() : "Medium")
                .status(req.getStatus() != null && !req.getStatus().isBlank() ? req.getStatus() : "On Track")
                .comments(req.getComments())
                .build();
                
        calculateGoalProgress(goal);
        return PerformanceGoalDTO.fromEntity(goalRepository.save(goal));
    }

    @Transactional
    public PerformanceGoalDTO updateGoal(UUID id, CreateGoalRequest updated) {
        PerformanceGoal goal = goalRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Goal not found"));
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        if (!goal.getOrganization().getId().equals(orgId)) {
            throw new AccessDeniedException("Access Denied");
        }

        UUID empId = goal.getEmployee() != null ? goal.getEmployee().getId() : updated.getEmployeeId();
        UUID cycleId = goal.getCycle() != null ? goal.getCycle().getId() : updated.getCycleId();
        validateGoalWeightage(orgId, empId, cycleId, updated.getWeightage(), id);

        goal.setTitle(updated.getTitle());
        goal.setDescription(updated.getDescription());
        if (updated.getCategory() != null) goal.setCategory(updated.getCategory());
        goal.setWeightage(updated.getWeightage());
        goal.setKpi(updated.getKpi());
        goal.setTargetValue(updated.getTargetValue());
        goal.setCurrentValue(updated.getCurrentValue());
        goal.setUnit(updated.getUnit());
        goal.setDueDate(updated.getDueDate());
        if (updated.getPriority() != null) goal.setPriority(updated.getPriority());
        if (updated.getStatus() != null) goal.setStatus(updated.getStatus());
        goal.setComments(updated.getComments());
        
        calculateGoalProgress(goal);
        return PerformanceGoalDTO.fromEntity(goalRepository.save(goal));
    }

    @Transactional
    public void deleteGoal(UUID id) {
        PerformanceGoal goal = goalRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Goal not found"));
        if (!goal.getOrganization().getId().equals(SecurityUtils.getCurrentOrganizationId())) {
            throw new AccessDeniedException("Access Denied");
        }
        goal.setStatus("Cancelled");
        goalRepository.save(goal);
    }

    private void calculateGoalProgress(PerformanceGoal goal) {
        if (goal.getTargetValue() != null && goal.getCurrentValue() != null && goal.getTargetValue().compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal percentage = goal.getCurrentValue()
                    .multiply(new BigDecimal(100))
                    .divide(goal.getTargetValue(), 0, RoundingMode.HALF_UP);
            goal.setProgress(Math.min(100, percentage.intValue()));
        }
    }

    // ─────────────────────────────────────────────────────────
    // SELF REVIEWS
    // ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<SelfReviewDTO> getSelfReviews() {
        List<SelfReview> reviews = selfReviewRepository.findByOrganizationId(SecurityUtils.getCurrentOrganizationId());
        if (isOwnScopeOnly()) {
            Employee own = requireOwnEmployee();
            reviews = reviews.stream()
                    .filter(r -> r.getEmployee() != null && own.getId().equals(r.getEmployee().getId()))
                    .collect(Collectors.toList());
        }
        return reviews.stream().map(SelfReviewDTO::fromEntity).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public SelfReviewDTO getSelfReviewById(UUID id) {
        SelfReview review = selfReviewRepository.findByIdAndOrganizationId(id, SecurityUtils.getCurrentOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Self Review not found"));
        if (isOwnScopeOnly()) {
            Employee own = requireOwnEmployee();
            if (review.getEmployee() == null || !own.getId().equals(review.getEmployee().getId())) {
                throw new AccessDeniedException("Access Denied: You can only view your own self reviews.");
            }
        }
        return SelfReviewDTO.fromEntity(review);
    }

    @Transactional
    public SelfReviewDTO createOrUpdateSelfReview(SubmitReviewRequest req, boolean submit, UUID id) {
        Organization org = getCurrentOrganization();

        // Prevent impersonation: OWN-scoped callers can only submit their own self review
        UUID effectiveEmployeeId = isOwnScopeOnly() ? requireOwnEmployee().getId() : req.getEmployeeId();
        
        SelfReview review;
        if (id != null) {
            review = selfReviewRepository.findByIdAndOrganizationId(id, org.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Review not found"));
            if (isOwnScopeOnly() && (review.getEmployee() == null || !effectiveEmployeeId.equals(review.getEmployee().getId()))) {
                throw new AccessDeniedException("Access Denied: You can only edit your own self review.");
            }
        } else {
            // Check if one already exists for this employee and cycle
            Optional<SelfReview> existing = selfReviewRepository.findByEmployeeIdAndCycleId(effectiveEmployeeId, req.getCycleId());
            if (existing.isPresent()) {
                review = existing.get();
            } else {
                Employee employee = employeeRepository.findById(effectiveEmployeeId)
                        .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));
                if (!employee.getOrganization().getId().equals(org.getId())) {
                    throw new AccessDeniedException("Access Denied");
                }
                AppraisalCycle cycle = cycleRepository.findById(req.getCycleId())
                        .orElseThrow(() -> new ResourceNotFoundException("Cycle not found"));
                if (!cycle.getOrganization().getId().equals(org.getId())) {
                    throw new AccessDeniedException("Access Denied");
                }
                
                review = SelfReview.builder()
                        .organization(org)
                        .employee(employee)
                        .cycle(cycle)
                        .goalRatings(new LinkedHashSet<>())
                        .competencyRatings(new LinkedHashSet<>())
                        .build();
            }
        }

        review.setStrengths(req.getStrengths());
        review.setAreasOfImprovement(req.getAreasOfImprovement());
        review.setOverallRating(req.getOverallRating());
        
        if (submit) {
            review.setStatus("Submitted");
            review.setSubmittedOn(LocalDateTime.now());
        } else {
            review.setStatus("Draft");
        }

        // Process Goal Ratings
        if (req.getGoalAchievement() != null) {
            review.getGoalRatings().clear();
            for (SubmitReviewRequest.GoalRatingSubmitDTO gReq : req.getGoalAchievement()) {
                PerformanceGoal goal = goalRepository.findById(gReq.getGoalId()).orElse(null);
                if (goal != null) {
                    SelfReviewGoalRating gr = SelfReviewGoalRating.builder()
                            .selfReview(review)
                            .goal(goal)
                            .employeeRating(gReq.getRating())
                            .employeeComment(gReq.getComments())
                            .build();
                    review.getGoalRatings().add(gr);
                }
            }
        }

        // Process Competency Ratings
        if (req.getCompetencyRatings() != null) {
            review.getCompetencyRatings().clear();
            for (SubmitReviewRequest.CompetencyRatingSubmitDTO cReq : req.getCompetencyRatings()) {
                Competency comp = competencyRepository.findById(cReq.getCompetencyId()).orElse(null);
                if (comp != null) {
                    SelfReviewCompetencyRating cr = SelfReviewCompetencyRating.builder()
                            .selfReview(review)
                            .competency(comp)
                            .employeeRating(cReq.getRating())
                            .employeeComment(cReq.getComments())
                            .build();
                    review.getCompetencyRatings().add(cr);
                }
            }
        }

        SelfReview savedSelfReview = selfReviewRepository.save(review);

        // Automatic Manager Review Link creation upon submission
        if (submit) {
            Employee reportingManager = savedSelfReview.getEmployee().getReportingManager();
            if (reportingManager != null) {
                ManagerReview existingManagerReview = managerReviewRepository.findBySelfReviewId(savedSelfReview.getId()).orElse(null);
                if (existingManagerReview == null) {
                    ManagerReview managerReview = ManagerReview.builder()
                            .organization(org)
                            .selfReview(savedSelfReview)
                            .employee(savedSelfReview.getEmployee())
                            .manager(reportingManager)
                            .cycle(savedSelfReview.getCycle())
                            .status("Pending")
                            .overallRating(BigDecimal.ZERO)
                            .goalRatings(new LinkedHashSet<>())
                            .competencyRatings(new LinkedHashSet<>())
                            .build();
                    managerReviewRepository.save(managerReview);
                }
            }
        }

        return SelfReviewDTO.fromEntity(savedSelfReview);
    }

    // ─────────────────────────────────────────────────────────
    // MANAGER REVIEWS
    // ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<ManagerReviewDTO> getManagerReviews() {
        return managerReviewRepository.findByOrganizationId(SecurityUtils.getCurrentOrganizationId())
                .stream().map(ManagerReviewDTO::fromEntity).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public ManagerReviewDTO getManagerReviewById(UUID id) {
        ManagerReview review = managerReviewRepository.findByIdAndOrganizationId(id, SecurityUtils.getCurrentOrganizationId())
                .orElseThrow(() -> new RuntimeException("Manager Review not found"));
        return ManagerReviewDTO.fromEntity(review);
    }

    @Transactional
    public ManagerReviewDTO submitManagerReview(UUID id, SubmitReviewRequest req, boolean submit) {
        ManagerReview review = managerReviewRepository.findByIdAndOrganizationId(id, SecurityUtils.getCurrentOrganizationId())
                .orElseThrow(() -> new RuntimeException("Manager Review not found"));
        
        review.setPromotionRecommendation(req.getPromotionRecommendation());
        review.setTrainingRecommendation(req.getTrainingRecommendation());
        review.setImprovementPlan(req.getImprovementPlan());
        review.setOverallRating(req.getOverallRating());
        review.setManagerComments(req.getManagerComments());
        
        if (submit) {
            review.setStatus("Completed");
            review.setCompletedOn(LocalDateTime.now());
        }

        // Process Goal Ratings
        if (req.getGoalAchievement() != null) {
            review.getGoalRatings().clear();
            for (SubmitReviewRequest.GoalRatingSubmitDTO gReq : req.getGoalAchievement()) {
                PerformanceGoal goal = goalRepository.findById(gReq.getGoalId()).orElse(null);
                if (goal != null) {
                    ManagerReviewGoalRating gr = ManagerReviewGoalRating.builder()
                            .managerReview(review)
                            .goal(goal)
                            .managerRating(gReq.getRating())
                            .managerComment(gReq.getComments())
                            .build();
                    review.getGoalRatings().add(gr);
                }
            }
        }

        // Process Competency Ratings
        if (req.getCompetencyRatings() != null) {
            review.getCompetencyRatings().clear();
            for (SubmitReviewRequest.CompetencyRatingSubmitDTO cReq : req.getCompetencyRatings()) {
                Competency comp = competencyRepository.findById(cReq.getCompetencyId()).orElse(null);
                if (comp != null) {
                    ManagerReviewCompetencyRating cr = ManagerReviewCompetencyRating.builder()
                            .managerReview(review)
                            .competency(comp)
                            .managerRating(cReq.getRating())
                            .managerComment(cReq.getComments())
                            .build();
                    review.getCompetencyRatings().add(cr);
                }
            }
        }

        ManagerReview saved = managerReviewRepository.save(review);
        
        if (submit) {
            // Auto create calibration record
            CalibrationRecord existingCal = calibrationRecordRepository.findByOrganizationIdAndCycleId(review.getOrganization().getId(), review.getCycle().getId())
                    .stream().filter(c -> c.getEmployee().getId().equals(review.getEmployee().getId()))
                    .findFirst().orElse(null);
                    
            if (existingCal == null) {
                CalibrationRecord cal = CalibrationRecord.builder()
                        .organization(review.getOrganization())
                        .employee(review.getEmployee())
                        .cycle(review.getCycle())
                        .currentRating(review.getOverallRating())
                        .status("Pending")
                        .build();
                calibrationRecordRepository.save(cal);
            } else {
                existingCal.setCurrentRating(review.getOverallRating());
                calibrationRecordRepository.save(existingCal);
            }
        }
        
        return ManagerReviewDTO.fromEntity(saved);
    }

    // ─────────────────────────────────────────────────────────
    // CALIBRATION RECORDS
    // ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<CalibrationRecordDTO> getCalibrationRecords() {
        return calibrationRecordRepository.findByOrganizationId(SecurityUtils.getCurrentOrganizationId())
                .stream().map(CalibrationRecordDTO::fromEntity).collect(Collectors.toList());
    }
    
    @Transactional(readOnly = true)
    public List<CalibrationRecordDTO> getCalibrationByCycle(UUID cycleId) {
        return calibrationRecordRepository.findByOrganizationIdAndCycleId(SecurityUtils.getCurrentOrganizationId(), cycleId)
                .stream().map(CalibrationRecordDTO::fromEntity).collect(Collectors.toList());
    }

    @Transactional
    public CalibrationRecordDTO updateCalibration(UUID id, CalibrationRecord updated) {
        CalibrationRecord rec = calibrationRecordRepository.findByIdAndOrganizationId(id, SecurityUtils.getCurrentOrganizationId())
                .orElseThrow(() -> new RuntimeException("Calibration record not found"));
        
        rec.setProposedRating(updated.getProposedRating());
        rec.setFinalRating(updated.getFinalRating());
        rec.setReviewer(updated.getReviewer());
        if (updated.getStatus() != null) rec.setStatus(updated.getStatus());
        return CalibrationRecordDTO.fromEntity(calibrationRecordRepository.save(rec));
    }
    
    @Transactional
    public CalibrationRecordDTO finalizeCalibration(UUID id) {
        CalibrationRecord rec = calibrationRecordRepository.findByIdAndOrganizationId(id, SecurityUtils.getCurrentOrganizationId())
                .orElseThrow(() -> new RuntimeException("Calibration record not found"));
        
        rec.setStatus("Finalized");
        if (rec.getFinalRating() == null && rec.getProposedRating() != null) {
            rec.setFinalRating(rec.getProposedRating());
        } else if (rec.getFinalRating() == null) {
            rec.setFinalRating(rec.getCurrentRating());
        }
        
        return CalibrationRecordDTO.fromEntity(calibrationRecordRepository.save(rec));
    }

    // ─────────────────────────────────────────────────────────
    // DASHBOARD & REPORTS
    // ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public PerformanceDashboardKpiDTO getPerformanceDashboardKPIs() {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        if (orgId == null) {
            return PerformanceDashboardKpiDTO.builder()
                    .activeCycles(0).pendingSelf(0).pendingManager(0)
                    .completedReviews(0).averageRating(0.0)
                    .topGoals(List.of()).cycleStatuses(List.of()).departmentRatings(List.of())
                    .build();
        }
        
        long activeCycles = cycleRepository.findByOrganizationIdAndStatus(orgId, "Active").size() + 
                            cycleRepository.findByOrganizationIdAndStatus(orgId, "Review Phase").size();

        long pendingSelf = selfReviewRepository.countByOrganizationIdAndStatus(orgId, "Pending") + 
                           selfReviewRepository.countByOrganizationIdAndStatus(orgId, "Draft");
                           
        long completedSelf = selfReviewRepository.countByOrganizationIdAndStatus(orgId, "Submitted");

        long pendingManager = managerReviewRepository.countByOrganizationIdAndStatus(orgId, "Pending");
        long completedManager = managerReviewRepository.countByOrganizationIdAndStatus(orgId, "Completed") +
                                managerReviewRepository.countByOrganizationIdAndStatus(orgId, "Submitted");

        // Calculate real average rating from finalized manager reviews or calibration
        List<ManagerReview> completedReviews = managerReviewRepository.findByOrganizationIdAndStatus(orgId, "Completed");
        double averageRating = completedReviews.stream()
                .filter(r -> r.getOverallRating() != null)
                .mapToDouble(r -> r.getOverallRating().doubleValue())
                .average().orElse(0.0);

        // Top Goals
        List<PerformanceDashboardKpiDTO.TopGoalDTO> topGoals = goalRepository.findTop3ByOrganizationIdOrderByProgressDesc(orgId).stream()
                .map(g -> PerformanceDashboardKpiDTO.TopGoalDTO.builder()
                        .id(g.getId().toString())
                        .title(g.getTitle())
                        .progress(g.getProgress())
                        .employeeName(g.getEmployee() != null ? g.getEmployee().getFirstName() + " " + g.getEmployee().getLastName() : "")
                        .build())
                .collect(Collectors.toList());

        // Cycle Statuses
        List<PerformanceDashboardKpiDTO.CycleStatusDTO> cycleStatuses = cycleRepository.findByOrganizationId(orgId).stream()
                .map(c -> PerformanceDashboardKpiDTO.CycleStatusDTO.builder()
                        .name(c.getName())
                        .value(c.getCompletionPercentage() != null ? c.getCompletionPercentage() : 0)
                        .build())
                .collect(Collectors.toList());

        return PerformanceDashboardKpiDTO.builder()
                .activeCycles(activeCycles)
                .pendingSelf(pendingSelf)
                .pendingManager(pendingManager)
                .completedReviews(completedSelf + completedManager)
                .averageRating(averageRating)
                .topGoals(topGoals)
                .cycleStatuses(cycleStatuses)
                .departmentRatings(getDepartmentRatings(null))
                .build();
    }

    @Transactional(readOnly = true)
    public List<DepartmentRatingDTO> getDepartmentRatings(UUID cycleId) {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        if (orgId == null) return List.of();
        List<PerformanceGoal> allGoals;
        
        if (cycleId != null) {
            allGoals = goalRepository.findByOrganizationIdAndCycleId(orgId, cycleId);
        } else {
            allGoals = goalRepository.findByOrganizationId(orgId);
        }
        
        Map<String, DepartmentData> deptMap = new HashMap<>();
        
        for (PerformanceGoal g : allGoals) {
            String deptName = (g.getEmployee() != null && g.getEmployee().getDepartment() != null) 
                    ? g.getEmployee().getDepartment().getDepartmentName() : "Unknown";
            
            deptMap.putIfAbsent(deptName, new DepartmentData(deptName));
            DepartmentData data = deptMap.get(deptName);
            
            if (g.getEmployee() != null) {
                data.employees.add(g.getEmployee().getId());
            }
            
            double rating = g.getProgress() != null ? g.getProgress() / 20.0 : 0.0;
            if (rating > 0) {
                data.totalRating += rating;
                data.ratedGoalsCount++;
            }
            
            if ("Completed".equals(g.getStatus()) || (g.getProgress() != null && g.getProgress() >= 100)) {
                data.topPerformers++;
            } else if (g.getProgress() != null && g.getProgress() < 50 && !"Draft".equals(g.getStatus())) {
                data.needsImprovement++;
            }
        }
        
        List<DepartmentRatingDTO> results = new ArrayList<>();
        for (DepartmentData data : deptMap.values()) {
            double avgRating = data.ratedGoalsCount > 0 ? data.totalRating / data.ratedGoalsCount : 0.0;
            
            results.add(DepartmentRatingDTO.builder()
                    .department(data.name)
                    .name(data.name)
                    .totalEmployees(data.employees.size())
                    .avgRating(avgRating)
                    .rating(avgRating)
                    .topPerformers(data.topPerformers)
                    .needsImprovement(data.needsImprovement)
                    .build());
        }
        
        return results;
    }

    private static class DepartmentData {
        String name;
        double totalRating = 0.0;
        int ratedGoalsCount = 0;
        int topPerformers = 0;
        int needsImprovement = 0;
        Set<UUID> employees = new HashSet<>();

        DepartmentData(String name) {
            this.name = name;
        }
    }
    
    @Transactional(readOnly = true)
    public List<Map<String, Object>> getPromotionRecommendations(UUID cycleId) {
        UUID orgId = SecurityUtils.getCurrentOrganizationId();
        List<ManagerReview> reviews;
        
        if (cycleId != null) {
            reviews = managerReviewRepository.findByOrganizationIdAndCycleId(orgId, cycleId);
        } else {
            reviews = managerReviewRepository.findByOrganizationId(orgId);
        }
        
        List<Map<String, Object>> recommendations = new ArrayList<>();
        for (ManagerReview r : reviews) {
            if (r.getPromotionRecommendation() != null && !r.getPromotionRecommendation().isBlank()) {
                Map<String, Object> map = new HashMap<>();
                map.put("employeeName", r.getEmployee().getFirstName() + " " + r.getEmployee().getLastName());
                map.put("department", r.getEmployee().getDepartment() != null ? r.getEmployee().getDepartment().getDepartmentName() : "Unknown");
                map.put("recommendation", r.getPromotionRecommendation());
                map.put("managerName", r.getManager().getFirstName() + " " + r.getManager().getLastName());
                recommendations.add(map);
            }
        }
        return recommendations;
    }
}
