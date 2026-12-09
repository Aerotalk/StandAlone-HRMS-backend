package com.grivetyglobals.invoiceiq.entity;

import com.grivetyglobals.invoiceiq.security.AesGcmAttributeConverter;
import jakarta.persistence.*;
import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * AUD-007 (ISO A.8.24 / SOC 2 CC6.7, C1.1):
 * All regulated national ID and statutory fields are encrypted at rest via AES-256-GCM.
 */
@Entity
@Table(name = "employee_statutory")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EntityListeners(AuditingEntityListener.class)
public class EmployeeStatutory {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "employee_id", nullable = false, unique = true)
    private Employee employee;

    @Convert(converter = AesGcmAttributeConverter.class)
    @Column(name = "pan_number", length = 512)
    private String panNumber;

    @Convert(converter = AesGcmAttributeConverter.class)
    @Column(name = "aadhaar_number", length = 512)
    private String aadhaarNumber;

    @Convert(converter = AesGcmAttributeConverter.class)
    @Column(name = "uan", length = 512)
    private String uan;

    @Convert(converter = AesGcmAttributeConverter.class)
    @Column(name = "pf_number", length = 512)
    private String pfNumber;

    @Convert(converter = AesGcmAttributeConverter.class)
    @Column(name = "esi_number", length = 512)
    private String esiNumber;

    @Convert(converter = AesGcmAttributeConverter.class)
    @Column(name = "passport_number", length = 512)
    private String passportNumber;

    @Column(name = "passport_expiry")
    private LocalDate passportExpiry;

    @Convert(converter = AesGcmAttributeConverter.class)
    @Column(name = "voter_id", length = 512)
    private String voterId;

    @Convert(converter = AesGcmAttributeConverter.class)
    @Column(name = "driving_license", length = 512)
    private String drivingLicense;

    @Column(name = "driving_license_expiry")
    private LocalDate drivingLicenseExpiry;

    @Column(name = "pf_applicable")
    private Boolean pfApplicable;

    @Column(name = "esi_applicable")
    private Boolean esiApplicable;

    @Column(name = "tax_regime", length = 20)
    private String taxRegime;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
