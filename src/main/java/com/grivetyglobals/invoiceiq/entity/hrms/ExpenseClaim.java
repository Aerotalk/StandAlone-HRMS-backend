package com.grivetyglobals.invoiceiq.entity.hrms;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.grivetyglobals.invoiceiq.entity.Department;
import com.grivetyglobals.invoiceiq.entity.Employee;
import com.grivetyglobals.invoiceiq.entity.Organization;
import jakarta.persistence.*;
import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "ecl_claims")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EntityListeners(AuditingEntityListener.class)
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class ExpenseClaim {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @Column(name = "claim_no", length = 30, nullable = false)
    private String claimNo;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "department_id")
    private Department department;

    // Decoupled from Project module: standalone cost center / project reference
    @Column(name = "cost_center_code", length = 100)
    private String costCenterCode;

    @Column(name = "cost_center_name", length = 200)
    private String costCenterName;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "template_id")
    private ExpenseClaimTemplate template;

    @Column(name = "title", length = 200, nullable = false)
    private String title;

    @Column(name = "total_claimed", precision = 12, scale = 2)
    private BigDecimal totalClaimed;

    @Column(name = "approved_amount", precision = 12, scale = 2)
    private BigDecimal approvedAmount;

    @Column(name = "status", length = 30)
    private String status;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "current_reviewer_id")
    private Employee currentReviewer;

    @Column(name = "submitted_on")
    private LocalDateTime submittedOn;

    @Column(name = "outstanding_advance", precision = 12, scale = 2)
    private BigDecimal outstandingAdvance;

    @Column(name = "currency", length = 10)
    private String currency;

    @Column(name = "remarks", length = 500)
    private String remarks;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Transient
    @JsonProperty("employeeName")
    public String getFlatEmployeeName() {
        return employee != null ? employee.getFirstName() + " " + employee.getLastName() : null;
    }

    @Transient
    @JsonProperty("departmentName")
    public String getFlatDepartmentName() {
        return department != null ? department.getDepartmentName() : null;
    }

    @Transient
    @JsonProperty("costCenter")
    public String getFlatCostCenterName() {
        return costCenterName != null ? costCenterName : costCenterCode;
    }

    @Transient
    @JsonProperty("templateName")
    public String getFlatTemplateName() {
        return template != null ? template.getTemplateName() : null;
    }

    @Transient
    @JsonProperty("templateId")
    public UUID getFlatTemplateId() {
        return template != null ? template.getId() : null;
    }
}
