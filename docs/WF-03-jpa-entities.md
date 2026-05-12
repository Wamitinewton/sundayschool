# WF-03 — JPA Entities

## Goal
Create all JPA entity classes that map to the database schema created in WF-02. Use Lombok to
reduce boilerplate. All entities are in the `com.newton.sundayschool.model` package.

## Prerequisites
- WF-01 (Lombok and JPA dependencies in pom.xml)
- WF-02 (Schema exists — Flyway's `ddl-auto: validate` will verify column mappings)

---

## Entities to Create

---

### `Admin.java`

Maps to the `admin` table. This is the single admin user loaded by Spring Security.

```java
package com.newton.sundayschool.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "admin")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Admin {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(nullable = false)
    private String name;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = OffsetDateTime.now();
    }
}
```

---

### `RefreshToken.java`

Maps to the `refresh_tokens` table. Stores SHA-256 hash of the raw token.

```java
package com.newton.sundayschool.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "refresh_tokens")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RefreshToken {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "admin_id", nullable = false)
    private Admin admin;

    @Column(name = "token_hash", nullable = false, unique = true)
    private String tokenHash;

    @Column(name = "expires_at", nullable = false)
    private OffsetDateTime expiresAt;

    @Column(nullable = false)
    private boolean revoked = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = OffsetDateTime.now();
    }
}
```

---

### `Parent.java`

Maps to the `parents` table. Phone number is the M-Pesa matching key. Name is nullable (ghost
parents created for unknown phone numbers).

```java
package com.newton.sundayschool.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "parents")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Parent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column
    private String name;

    @Column(name = "phone_number", nullable = false, unique = true)
    private String phoneNumber;

    @OneToMany(mappedBy = "parent", fetch = FetchType.LAZY)
    @Builder.Default
    private List<Child> children = new ArrayList<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = updatedAt = OffsetDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = OffsetDateTime.now();
    }
}
```

---

### `Child.java`

Maps to the `children` table. `parent_id` can be null if parent is deleted (ON DELETE SET NULL).

```java
package com.newton.sundayschool.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "children")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Child {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "first_name", nullable = false)
    private String firstName;

    @Column(name = "last_name", nullable = false)
    private String lastName;

    @Column(name = "date_of_birth", nullable = false)
    private LocalDate dateOfBirth;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id")
    private Parent parent;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = updatedAt = OffsetDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = OffsetDateTime.now();
    }
}
```

---

### `Payment.java`

Maps to the `payments` table. Uses two PostgreSQL enums via `@Enumerated(STRING)`.

```java
package com.newton.sundayschool.model;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "payments")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Payment {

    public enum Status   { PROCESSING, ALLOCATED, UNALLOCATED, CANCELLED }
    public enum Source   { C2B, STK_PUSH }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "phone_number", nullable = false)
    private String phoneNumber;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(name = "mpesa_ref", nullable = false, unique = true)
    private String mpesaRef;

    @Column(name = "account_reference")
    private String accountReference;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Source source;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private Status status = Status.PROCESSING;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id")
    private Parent parent;

    @Column(name = "checkout_request_id")
    private String checkoutRequestId;

    @Column(name = "flag_reason")
    private String flagReason;

    @Column(name = "received_at", nullable = false, updatable = false)
    private OffsetDateTime receivedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        if (receivedAt == null) receivedAt = OffsetDateTime.now();
        createdAt = OffsetDateTime.now();
    }
}
```

> **Note on PostgreSQL enum columns:** Spring/Hibernate maps `@Enumerated(EnumType.STRING)` to
> PostgreSQL `VARCHAR`-style columns by default. Because the schema uses `CREATE TYPE ... AS ENUM`,
> you must add the following Hibernate property in `application.yml` to avoid type mismatch errors:
>
> ```yaml
> spring:
>   jpa:
>     properties:
>       hibernate:
>         type:
>           preferred_uuid_jdbc_type: CHAR
> ```
>
> Alternatively, use a custom `AttributeConverter` for each PostgreSQL enum type. The simplest
> approach that avoids additional converters is to use `columnDefinition` on the `@Column`:
>
> ```java
> @Column(nullable = false, columnDefinition = "payment_status")
> ```
>
> Choose one approach and apply it consistently across `Payment`, `Expense`, etc.

---

### `Allocation.java`

Maps to the `allocations` table. Junction between `payments` and `children`.

```java
package com.newton.sundayschool.model;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "allocations")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Allocation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "payment_id", nullable = false)
    private Payment payment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "child_id", nullable = false)
    private Child child;

    @Column(name = "amount_allocated", nullable = false, precision = 12, scale = 2)
    private BigDecimal amountAllocated;

    @Column(name = "allocated_by", nullable = false)
    @Builder.Default
    private String allocatedBy = "AUTO";

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = OffsetDateTime.now();
    }
}
```

---

### `Expense.java`

Maps to the `expenses` table.

```java
package com.newton.sundayschool.model;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "expenses")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Expense {

    public enum Category { SUPPLIES, EVENT, WELFARE, UTILITIES, TRAINING, OTHER }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Category category;

    @Column(name = "expense_date", nullable = false)
    private LocalDate expenseDate;

    @Column(name = "approved_by")
    private String approvedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = OffsetDateTime.now();
    }
}
```

---

### `SpecialFund.java`

Maps to the `special_funds` table. The BIRTHDAY fund is the only row in scope.

```java
package com.newton.sundayschool.model;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "special_funds")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SpecialFund {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true)
    private String name;

    @Column(nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal balance = BigDecimal.ZERO;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = updatedAt = OffsetDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = OffsetDateTime.now();
    }
}
```

---

### `SpecialFundTransaction.java`

Maps to the `special_fund_transactions` table. Records each deposit/withdrawal.

```java
package com.newton.sundayschool.model;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "special_fund_transactions")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SpecialFundTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fund_id", nullable = false)
    private SpecialFund fund;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "payment_id")
    private Payment payment;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 5)
    private String direction;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "transacted_at", nullable = false)
    private OffsetDateTime transactedAt;

    @PrePersist
    protected void onCreate() {
        if (transactedAt == null) transactedAt = OffsetDateTime.now();
    }
}
```

---

## Acceptance Criteria

- `mvn spring-boot:run` starts with no `SchemaValidationException` from Hibernate/Flyway.
- Each entity file compiles cleanly (`mvn compile`).
- All Lombok annotations generate getters, setters, builders, and constructors without errors.
- No `@Column` name mismatches with the SQL schema from WF-02.
