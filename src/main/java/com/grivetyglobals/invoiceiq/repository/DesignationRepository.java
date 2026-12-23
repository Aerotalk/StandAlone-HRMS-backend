package com.grivetyglobals.invoiceiq.repository;

import com.grivetyglobals.invoiceiq.entity.Designation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

/**
 * Repository interface for DesignationRepository.
 */
@Repository
public interface DesignationRepository extends JpaRepository<Designation, UUID> {
    List<Designation> findByOrganizationId(UUID organizationId);

    @Query("SELECT d FROM Designation d WHERE d.organization.id = :organizationId AND (:companyId IS NULL OR d.company.id = :companyId)")
    List<Designation> findByOrganizationIdAndCompanyId(@Param("organizationId") UUID organizationId, @Param("companyId") UUID companyId);

    @Query("SELECT COUNT(d) > 0 FROM Designation d WHERE d.organization.id = :organizationId "
         + "AND ((cast(:companyId as uuid) IS NULL AND d.company IS NULL) OR d.company.id = :companyId) "
         + "AND LOWER(TRIM(d.designationCode)) = LOWER(TRIM(:code))")
    boolean existsDuplicateCode(@Param("organizationId") UUID organizationId, @Param("companyId") UUID companyId, @Param("code") String code);

    @Query("SELECT COUNT(d) > 0 FROM Designation d WHERE d.organization.id = :organizationId "
         + "AND ((cast(:companyId as uuid) IS NULL AND d.company IS NULL) OR d.company.id = :companyId) "
         + "AND LOWER(TRIM(d.designationCode)) = LOWER(TRIM(:code)) AND d.id <> :excludeId")
    boolean existsDuplicateCodeExcluding(@Param("organizationId") UUID organizationId, @Param("companyId") UUID companyId, @Param("code") String code, @Param("excludeId") UUID excludeId);
}
