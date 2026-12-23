package com.grivetyglobals.invoiceiq.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

/**
 * Safe self-service profile update payload for authenticated employees updating their own profile.
 * Excludes privileged fields (role, department, designation, employmentStatus, joiningDate, workEmail).
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class EmployeeSelfUpdateRequest {

    @JsonAlias({"phoneNumber", "mobile"})
    private String phone;

    private String alternatePhone;

    private String maritalStatus;

    private String bloodGroup;

    private String fatherName;

    @JsonAlias({"profilePhoto", "profilePicture"})
    private UUID profilePicture;
}
