package com.grivetyglobals.invoiceiq.repository;

import com.grivetyglobals.invoiceiq.entity.Employee;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository interface for EmployeeRepository.
 */
@Repository
public interface EmployeeRepository extends JpaRepository<Employee, UUID> {
       
       @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"user", "department", "designation"})
       Optional<Employee> findByUserId(UUID userId);

       @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"user", "department", "designation"})
       Optional<Employee> findFirstByOrganizationIdAndWorkEmailIgnoreCase(UUID organizationId, String workEmail);

       boolean existsByOrganizationIdAndEmployeeCode(UUID organizationId, String employeeCode);

       @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"user", "department", "designation"})
       Optional<Employee> findById(UUID id);

       List<Employee> findByOrganizationId(UUID organizationId);

       @Query("SELECT COUNT(e) FROM Employee e WHERE e.organization.id = :organizationId")
       long countByOrganizationId(@Param("organizationId") UUID organizationId);

       @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"user", "department", "designation"})
       @Query("SELECT e FROM Employee e " +
                     "LEFT JOIN e.designation d " +
                     "LEFT JOIN d.role r " +
                     "WHERE e.organization.id = :organizationId " +
                     "AND (cast(:companyId as uuid) IS NULL OR e.company.id = :companyId OR EXISTS (SELECT 1 FROM UserRole ur WHERE ur.user = e.user AND ur.company.id = :companyId)) " +
                     "AND (cast(:departmentId as uuid) IS NULL OR e.department.id = :departmentId) " +
                     "AND (CAST(:status AS text) IS NULL OR LOWER(e.employmentStatus) = LOWER(CAST(:status AS text))) " +
                     "AND (CAST(:keyword AS text) IS NULL OR LOWER(e.firstName) LIKE LOWER(CONCAT('%', CAST(:keyword AS text), '%')) " +
                     "OR LOWER(e.lastName) LIKE LOWER(CONCAT('%', CAST(:keyword AS text), '%')) " +
                     "OR LOWER(e.employeeCode) LIKE LOWER(CONCAT('%', CAST(:keyword AS text), '%')) " +
                     "OR LOWER(COALESCE(e.workEmail, '')) LIKE LOWER(CONCAT('%', CAST(:keyword AS text), '%'))) " +
                     "AND (CAST(:roleName AS text) IS NULL OR LOWER(r.roleName) LIKE LOWER(CONCAT('%', CAST(:roleName AS text), '%')))")
       List<Employee> searchAndFilterEmployees(
                     @Param("organizationId") UUID organizationId,
                     @Param("companyId") UUID companyId,
                     @Param("departmentId") UUID departmentId,
                     @Param("status") String status,
                     @Param("keyword") String keyword,
                     @Param("roleName") String roleName);
}
