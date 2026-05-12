package com.newton.sundayschool.repository;

import com.newton.sundayschool.model.Payment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    boolean existsByMpesaRef(String mpesaRef);

    Optional<Payment> findByMpesaRef(String mpesaRef);

    Optional<Payment> findByCheckoutRequestId(String checkoutRequestId);

    List<Payment> findByStatusOrderByReceivedAtAsc(Payment.Status status);

    @Query("SELECT p FROM Payment p WHERE " +
           "(:status IS NULL OR p.status = :status) AND " +
           "(:source IS NULL OR p.source = :source) AND " +
           "(:from IS NULL OR p.receivedAt >= :from) AND " +
           "(:to IS NULL OR p.receivedAt <= :to)")
    Page<Payment> findFiltered(
            @Param("status") Payment.Status status,
            @Param("source") Payment.Source source,
            @Param("from") OffsetDateTime from,
            @Param("to") OffsetDateTime to,
            Pageable pageable);

    @Query("SELECT COALESCE(SUM(p.amount), 0) FROM Payment p WHERE p.status = 'ALLOCATED'")
    BigDecimal sumAllocatedPayments();

    List<Payment> findTop10ByStatusOrderByReceivedAtDesc(Payment.Status status);

    List<Payment> findTop5ByStatusOrderByReceivedAtDesc(Payment.Status status);

    long countByStatus(Payment.Status status);

    List<Payment> findByParentIdOrderByReceivedAtDesc(UUID parentId);
}
