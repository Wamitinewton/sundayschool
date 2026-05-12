# WF-02 — Database Migrations (Flyway)

## Goal
Create all Flyway SQL migration scripts that define the complete PostgreSQL schema. All primary
keys are UUID. All timestamps are TIMESTAMPTZ stored in UTC.

## Prerequisites
- WF-01 complete (Flyway dependency in pom.xml, migration directory exists, application.yml
  configured with `flyway.locations: classpath:db/migration`).
- PostgreSQL is running (via Docker Compose or local install).

---

## Migration Files

All files go in `src/main/resources/db/migration/`. Flyway runs them in version order.

---

### V1__create_admin.sql

```sql
CREATE TABLE admin (
    id            UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    email         VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    name          VARCHAR(255) NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);
```

---

### V2__create_parents_children.sql

```sql
CREATE TABLE parents (
    id           UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    name         VARCHAR(255),
    phone_number VARCHAR(20) NOT NULL UNIQUE,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_parents_phone ON parents(phone_number);

CREATE TABLE children (
    id            UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    first_name    VARCHAR(100) NOT NULL,
    last_name     VARCHAR(100) NOT NULL,
    date_of_birth DATE         NOT NULL,
    parent_id     UUID REFERENCES parents(id) ON DELETE SET NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_children_parent ON children(parent_id);
```

---

### V3__create_payments_allocations.sql

```sql
CREATE TYPE payment_status AS ENUM ('PROCESSING', 'ALLOCATED', 'UNALLOCATED', 'CANCELLED');
CREATE TYPE payment_source AS ENUM ('C2B', 'STK_PUSH');

CREATE TABLE payments (
    id                    UUID           PRIMARY KEY DEFAULT gen_random_uuid(),
    phone_number          VARCHAR(20)    NOT NULL,
    amount                NUMERIC(12,2)  NOT NULL,
    mpesa_ref             VARCHAR(50)    NOT NULL UNIQUE,
    account_reference     VARCHAR(100),
    source                payment_source NOT NULL,
    status                payment_status NOT NULL DEFAULT 'PROCESSING',
    parent_id             UUID REFERENCES parents(id) ON DELETE SET NULL,
    checkout_request_id   VARCHAR(100),
    flag_reason           VARCHAR(50),
    received_at           TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    created_at            TIMESTAMPTZ    NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_payments_phone      ON payments(phone_number);
CREATE INDEX idx_payments_mpesa_ref  ON payments(mpesa_ref);
CREATE INDEX idx_payments_status     ON payments(status);
CREATE INDEX idx_payments_checkout   ON payments(checkout_request_id);

CREATE TABLE allocations (
    id               UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    payment_id       UUID          NOT NULL REFERENCES payments(id) ON DELETE CASCADE,
    child_id         UUID          NOT NULL REFERENCES children(id) ON DELETE CASCADE,
    amount_allocated NUMERIC(12,2) NOT NULL,
    allocated_by     VARCHAR(20)   NOT NULL DEFAULT 'AUTO',
    created_at       TIMESTAMPTZ   NOT NULL DEFAULT NOW(),

    UNIQUE (payment_id, child_id)
);

CREATE INDEX idx_allocations_payment ON allocations(payment_id);
CREATE INDEX idx_allocations_child   ON allocations(child_id);
```

> Note: `CANCELLED` is added to the `payment_status` enum here to cover STK Push cancellations
> (see WF-10). `checkout_request_id` stores the Daraja `CheckoutRequestID` for STK push
> correlation. `flag_reason` stores the triage flag code on UNALLOCATED payments.

---

### V4__create_expenses.sql

```sql
CREATE TYPE expense_category AS ENUM (
    'SUPPLIES', 'EVENT', 'WELFARE', 'UTILITIES', 'TRAINING', 'OTHER'
);

CREATE TABLE expenses (
    id           UUID             PRIMARY KEY DEFAULT gen_random_uuid(),
    amount       NUMERIC(12,2)    NOT NULL,
    description  TEXT             NOT NULL,
    category     expense_category NOT NULL,
    expense_date DATE             NOT NULL,
    approved_by  VARCHAR(255),
    created_at   TIMESTAMPTZ      NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_expenses_date     ON expenses(expense_date);
CREATE INDEX idx_expenses_category ON expenses(category);
```

---

### V5__create_special_funds.sql

```sql
CREATE TABLE special_funds (
    id         UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    name       VARCHAR(100)  NOT NULL UNIQUE,
    balance    NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    created_at TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ   NOT NULL DEFAULT NOW()
);

CREATE TABLE special_fund_transactions (
    id            UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    fund_id       UUID          NOT NULL REFERENCES special_funds(id),
    payment_id    UUID          REFERENCES payments(id) ON DELETE SET NULL,
    amount        NUMERIC(12,2) NOT NULL,
    direction     VARCHAR(5)    NOT NULL CHECK (direction IN ('IN', 'OUT')),
    description   TEXT,
    transacted_at TIMESTAMPTZ   NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_sft_fund    ON special_fund_transactions(fund_id);
CREATE INDEX idx_sft_payment ON special_fund_transactions(payment_id);

-- Seed the BIRTHDAY fund row
INSERT INTO special_funds (name, balance) VALUES ('BIRTHDAY', 0.00);
```

---

### V6__create_refresh_tokens.sql

```sql
CREATE TABLE refresh_tokens (
    id         UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    admin_id   UUID         NOT NULL REFERENCES admin(id) ON DELETE CASCADE,
    token_hash VARCHAR(255) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ  NOT NULL,
    revoked    BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_refresh_tokens_admin ON refresh_tokens(admin_id);
CREATE INDEX idx_refresh_tokens_hash  ON refresh_tokens(token_hash);
```

---

### V7__seed_admin.sql

Seeds the single admin account. The password below is `Sunday@2024` — bcrypt hash at strength 12.
**Change this password before any production deployment.**

```sql
INSERT INTO admin (email, password_hash, name)
VALUES (
    'admin@sundayschool.com',
    '$2a$12$wl.SGY/rG6YHjExM4ya/aucjXqP3B5Xh08qHBtdF6y6X6jtlipJoO',
    'Admin'
);
```

> To generate a new bcrypt hash for a different password, use:
> ```
> htpasswd -bnBC 12 "" "YourPassword" | tr -d ':\n'
> ```
> Or generate one in a Spring Boot test using `new BCryptPasswordEncoder(12).encode("password")`.

---

## Acceptance Criteria

- Running `docker compose up db` then `mvn spring-boot:run` causes Flyway to apply all 7
  migrations in order with no errors.
- Connecting to the database shows all tables: `admin`, `parents`, `children`, `payments`,
  `allocations`, `expenses`, `special_funds`, `special_fund_transactions`, `refresh_tokens`.
- The `special_funds` table has one row: `('BIRTHDAY', 0.00)`.
- The `admin` table has one row with `email = 'admin@sundayschool.com'`.
- Running `mvn spring-boot:run` a second time does not re-apply migrations (Flyway idempotency).
