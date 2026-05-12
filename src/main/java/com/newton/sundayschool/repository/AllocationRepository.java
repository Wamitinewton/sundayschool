package com.newton.sundayschool.repository;

import com.newton.sundayschool.model.Allocation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface AllocationRepository extends JpaRepository<Allocation, UUID> {

    List<Allocation> findByPaymentId(UUID paymentId);

    Page<Allocation> findByChildId(UUID childId, Pageable pageable);

    @Query("SELECT COALESCE(SUM(a.amountAllocated), 0) FROM Allocation a WHERE a.child.id = :childId")
    BigDecimal sumByChildId(@Param("childId") UUID childId);

    @Query("SELECT COALESCE(SUM(a.amountAllocated), 0) FROM Allocation a WHERE a.child IS NOT NULL")
    BigDecimal totalGeneralContributions();

    List<Allocation> findByChildIdOrderByCreatedAtDesc(UUID childId);

    @Query(value = """
            SELECT DATE_TRUNC('month', p.received_at) AS month,
                   SUM(a.amount_allocated)             AS total
            FROM allocations a
            JOIN payments p ON a.payment_id = p.id
            WHERE p.status = 'ALLOCATED'
              AND a.child_id IS NOT NULL
              AND (:year IS NULL OR EXTRACT(YEAR FROM p.received_at) = :year)
            GROUP BY DATE_TRUNC('month', p.received_at)
            ORDER BY month DESC
            """, nativeQuery = true)
    List<Object[]> monthlyContributions(@Param("year") Integer year);
}
