package com.grivetyglobals.invoiceiq.dto.hrms.performance;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateCycleRequest {

    @NotBlank(message = "Name is required")
    private String name;
    
    private String type;
    private String period;
    
    @NotNull(message = "Start date is required")
    private LocalDate startDate;

    @NotNull(message = "End date is required")
    private LocalDate endDate;
    
    private LocalDate selfReviewDeadline;
    private LocalDate managerReviewDeadline;
    private LocalDate hrReviewDeadline;
    
    private String status;
    private String description;
    
    private List<String> targetDepartments;
    private List<String> targetLocations;
}
