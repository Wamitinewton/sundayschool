# WF-04 — Spring Data JPA Repositories

## Goal
Create all Spring Data JPA repository interfaces that the service layer will depend on. Include
custom JPQL/native queries where needed for filtering, aggregation, and business logic lookups.

## Prerequisites
- WF-03 complete (all JPA entity classes exist).

---

## Repositories

All files go in `com.newton.sundayschool.repository`.

---

### `AdminRepository.java`

```java
package com.newton.sundayschool.repository;

import com.newton.sundayschool.model.Admin;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;

public interface AdminRepository extends JpaRepository<Admin, UUID> {
    Optional<Admin> findByEmail(String email);
}
```

---

### `RefreshTokenRepository.java`

```java
package com.newton.sundayschool.repository;

import com.newton.sundayschool.model.RefreshToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    @Modifying
    @Query("DELETE FROM RefreshToken rt WHERE rt.expiresAt < :now")
    int deleteExpiredTokens(@Param("now") OffsetDateTime now);
}
```

---

### `ParentRepository.java`

```java
package com.newton.sundayschool.repository;

import com.newton.sundayschool.model.Parent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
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
    java.math.BigDecimal sumContributionsByParentId(@Param("parentId") UUID parentId);
}
```

---

### `ChildRepository.java`

```java
package com.newton.sundayschool.repository;

import com.newton.sundayschool.model.Child;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.UUID;

public interface ChildRepository extends JpaRepository<Child, UUID> {

    List<Child> findByParentId(UUID parentId);

    long countByParentId(UUID parentId);

    @Query("SELECT c FROM Child c WHERE LOWER(c.firstName) LIKE LOWER(CONCAT('%', :search, '%')) " +
           "OR LOWER(c.lastName) LIKE LOWER(CONCAT('%', :search, '%'))")
    Page<Child> searchChildren(@Param("search") String search, Pageable pageable);

    // Fuzzy child lookup by name for the allocation engine
    @Query("SELECT c FROM Child c WHERE c.parent.id = :parentId AND " +
           "(LOWER(c.firstName) = LOWER(:name) OR LOWER(CONCAT(c.firstName, ' ', c.lastName)) = LOWER(:name) " +
           "OR LOWER(c.firstName) LIKE LOWER(CONCAT(:name, '%')))")
    List<Child> findByParentIdAndNameFuzzy(@Param("parentId") UUID parentId, @Param("name") String name);

    // Children with birthdays in a given month
    @Query(value = "SELECT * FROM children WHERE EXTRACT(MONTH FROM date_of_birth) = :month " +
                   "ORDER BY EXTRACT(DAY FROM date_of_birth)", nativeQuery = true)
    List<Child> findByBirthMonth(@Param("month") int month);
}
```

---

### `PaymentRepository.java`

```java
package com.newton.sundayschool.repository;

import com.newton.sundayschool.model.Payment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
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
    java.math.BigDecimal sumAllocatedPayments();
}
```

---

### `AllocationRepository.java`

```java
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

    // Total general contributions (excludes birthday fund — birthday allocations have no child)
    @Query("SELECT COALESCE(SUM(a.amountAllocated), 0) FROM Allocation a WHERE a.child IS NOT NULL")
    BigDecimal totalGeneralContributions();

    // Monthly contributions aggregated — use native SQL for DATE_TRUNC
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
```

---

### `ExpenseRepository.java`

```java
package com.newton.sundayschool.repository;

import com.newton.sundayschool.model.Expense;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public interface ExpenseRepository extends JpaRepository<Expense, UUID> {

    @Query("SELECT e FROM Expense e WHERE " +
           "(:category IS NULL OR e.category = :category) AND " +
           "(:from IS NULL OR e.expenseDate >= :from) AND " +
           "(:to IS NULL OR e.expenseDate <= :to)")
    Page<Expense> findFiltered(
            @Param("category") Expense.Category category,
            @Param("from") LocalDate from,
            @Param("to") LocalDate to,
            Pageable pageable);

    @Query("SELECT COALESCE(SUM(e.amount), 0) FROM Expense e")
    BigDecimal sumAllExpenses();

    @Query(value = """
            SELECT DATE_TRUNC('month', expense_date) AS month,
                   SUM(amount)                       AS total
            FROM expenses
            WHERE (:year IS NULL OR EXTRACT(YEAR FROM expense_date) = :year)
            GROUP BY DATE_TRUNC('month', expense_date)
            ORDER BY month DESC
            """, nativeQuery = true)
    java.util.List<Object[]> monthlyExpenses(@Param("year") Integer year);
}
```

---

### `SpecialFundRepository.java`

```java
package com.newton.sundayschool.repository;

import com.newton.sundayschool.model.SpecialFund;
import com.newton.sundayschool.model.SpecialFundTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SpecialFundRepository extends JpaRepository<SpecialFund, UUID> {
    Optional<SpecialFund> findByName(String name);
}
```

Also create **`SpecialFundTransactionRepository.java`** in the same package:

```java
package com.newton.sundayschool.repository;

import com.newton.sundayschool.model.SpecialFundTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface SpecialFundTransactionRepository extends JpaRepository<SpecialFundTransaction, UUID> {
    List<SpecialFundTransaction> findByFundIdOrderByTransactedAtDesc(UUID fundId);
    List<SpecialFundTransaction> findTop10ByFundIdOrderByTransactedAtDesc(UUID fundId);
}
```

---

## Acceptance Criteria

- `mvn compile` succeeds with all repository interfaces.
- No circular dependencies or missing entity references.
- Custom JPQL queries use entity field names (not column names) — e.g., `a.amountAllocated`,
  not `a.amount_allocated`.
- Native queries use actual column/table names exactly as defined in WF-02 SQL.
