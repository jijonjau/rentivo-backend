package com.rentivo.rental_saas.repository;

import com.rentivo.rental_saas.entity.Users;
import com.rentivo.rental_saas.utils.EntityStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserRepo extends JpaRepository<Users, Long> {
    @EntityGraph(attributePaths = "role")
    Optional<Users> findByEmail(String email);

    boolean existsByEmail(String email);

    @Query("""
            SELECT DISTINCT u
            FROM Users u
            LEFT JOIN FETCH u.role r
            LEFT JOIN FETCH r.permissions
            WHERE u.id = :userId
            """)
    Optional<Users> findByIdWithRoleAndPermissions(
            @Param("userId") Long userId
    );

    @Query("""
            SELECT DISTINCT u
            FROM Users u
            JOIN FETCH u.role r
            LEFT JOIN FETCH r.permissions
            WHERE u.email = :email
            """)
    Optional<Users> findByEmailWithRoleAndPermissions(
            @Param("email") String email
    );

    boolean existsByPhoneNumber(String phoneNumber);

    @Query(
            value = """
                    SELECT u FROM Users u
                    LEFT JOIN FETCH u.role r
                    WHERE (:status IS NULL OR u.status = :status)
                    AND (
                        CAST(:search AS string) IS NULL OR
                        LOWER(u.firstName) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) OR
                        LOWER(u.lastName) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) OR
                        LOWER(u.email) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) OR
                        LOWER(u.phoneNumber) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%'))
                    )
                    AND (
                        (:agencyId IS NULL AND :landlordId IS NULL)
                        OR (:agencyId IS NOT NULL AND u.agencyId = :agencyId)
                        OR (:landlordId IS NOT NULL AND u.landlordId = :landlordId)
                    )
                    """,
            countQuery = """
                    SELECT COUNT(u) FROM Users u
                    WHERE (:status IS NULL OR u.status = :status)
                    AND (
                        CAST(:search AS string) IS NULL OR
                        LOWER(u.firstName) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) OR
                        LOWER(u.lastName) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) OR
                        LOWER(u.email) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) OR
                        LOWER(u.phoneNumber) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%'))
                    )
                    AND (
                        (:agencyId IS NULL AND :landlordId IS NULL)
                        OR (:agencyId IS NOT NULL AND u.agencyId = :agencyId)
                        OR (:landlordId IS NOT NULL AND u.landlordId = :landlordId)
                    )
                    """
    )
    Page<Users> findAllWithFilters(
            @Param("status") EntityStatus status,
            @Param("search") String search,
            @Param("agencyId") Long agencyId,
            @Param("landlordId") Long landlordId,
            Pageable pageable
    );

    Optional<Users> findByIdAndAgencyId(Long userId, Long agencyId);
}
