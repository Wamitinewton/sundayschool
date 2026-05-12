package com.newton.sundayschool.repository;

import com.newton.sundayschool.model.Parent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

public interface ParentRepository extends JpaRepository<Parent, UUID> {

    Optional<Parent> findByPhoneNumber(String phoneNumber);

    boolean existsByPhoneNumber(String phoneNumber);

    @Query("SELECT p FROM Parent p WHERE LOWER(p.name) LIKE LOWER(CONCAT('%', :search, '%')) " +
           "OR p.phoneNumber LIKE CONCAT('%', :search, '%')")
    Page<Parent> searchParents(@Param("search") String search, Pageable pageable);

    @Query("SELECT COALESCE(SUM(a.amountAllocated), 0) FROM Allocation a " +
           "WHERE a.payment.parent.id = :parentId")
    BigDecimal sumContributionsByParentId(@Param("parentId") UUID parentId);
}
